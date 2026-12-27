package tn.lanci.identity.verification.infra.persistence.document;

import static tn.lanci.identity.verification.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.verification.infra.persistence.support.Sql.ts;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.document.StoredDocument;

@Repository
public class JdbcDocumentRepository implements DocumentRepository {

  private final JdbcClient jdbc;

  JdbcDocumentRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<StoredDocument> findByCase(UUID caseId) {
    return jdbc.sql("SELECT * FROM verification_documents WHERE case_id = :c ORDER BY kind")
        .param("c", caseId).query(JdbcDocumentRepository::read).list();
  }

  @Override
  public Optional<StoredDocument> find(UUID caseId, DocumentKind kind) {
    return jdbc.sql("SELECT * FROM verification_documents WHERE case_id = :c AND kind = :k")
        .param("c", caseId).param("k", kind.name()).query(JdbcDocumentRepository::read).optional();
  }

  @Override
  public void save(StoredDocument d) {
    jdbc.sql("INSERT INTO verification_documents (id, case_id, kind, file_name, content_type, size_bytes,"
            + " storage_key, wrapped_key, uploaded_at, ocr_status, ocr_name_found, ocr_cin_found)"
            + " VALUES (:id, :c, :k, :n, :t, :s, :key, :wrapped, :at, :ocr, :name, :cin)"
            + " ON CONFLICT (case_id, kind) DO UPDATE SET id = EXCLUDED.id, file_name = EXCLUDED.file_name,"
            + " content_type = EXCLUDED.content_type, size_bytes = EXCLUDED.size_bytes,"
            + " storage_key = EXCLUDED.storage_key, wrapped_key = EXCLUDED.wrapped_key,"
            + " uploaded_at = EXCLUDED.uploaded_at, ocr_status = EXCLUDED.ocr_status,"
            + " ocr_name_found = EXCLUDED.ocr_name_found, ocr_cin_found = EXCLUDED.ocr_cin_found")
        .param("id", d.id()).param("c", d.caseId()).param("k", d.kind().name())
        .param("n", d.fileName()).param("t", d.contentType()).param("s", d.sizeBytes())
        .param("key", d.storageKey()).param("wrapped", d.wrappedKey()).param("at", ts(d.uploadedAt()))
        .param("ocr", d.ocr() == null ? null : d.ocr().status())
        .param("name", d.ocr() == null ? null : d.ocr().nameFound())
        .param("cin", d.ocr() == null ? null : d.ocr().cinFound()).update();
  }

  @Override
  public void deleteAll(UUID caseId) {
    jdbc.sql("DELETE FROM verification_documents WHERE case_id = :c").param("c", caseId).update();
  }

  private static StoredDocument read(ResultSet rs, int row) throws SQLException {
    return new StoredDocument(rs.getObject("id", UUID.class), rs.getObject("case_id", UUID.class),
        DocumentKind.valueOf(rs.getString("kind")), rs.getString("file_name"), rs.getString("content_type"),
        rs.getLong("size_bytes"), rs.getString("storage_key"), rs.getString("wrapped_key"),
        instant(rs, "uploaded_at"), ocrOf(rs));
  }

  private static StoredDocument.OcrNote ocrOf(ResultSet rs) throws SQLException {
    String status = rs.getString("ocr_status");
    if (status == null) {
      return null;
    }
    boolean nameNull = rs.getObject("ocr_name_found") == null;
    boolean cinNull = rs.getObject("ocr_cin_found") == null;
    return new StoredDocument.OcrNote(status, nameNull ? null : rs.getBoolean("ocr_name_found"),
        cinNull ? null : rs.getBoolean("ocr_cin_found"));
  }
}
