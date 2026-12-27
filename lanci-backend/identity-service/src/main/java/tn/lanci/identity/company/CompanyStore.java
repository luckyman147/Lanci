package tn.lanci.identity.company;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.auth.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

/** Tables company_verifications and company_documents. */
@Repository
class CompanyStore {

  /** One stored document; the file itself is encrypted in the document storage under {@code storageKey}. */
  record Doc(UUID id, UUID caseId, String kind, String fileName, String contentType, long sizeBytes,
      String storageKey, String wrappedKey, Instant uploadedAt) {}

  record QueueRow(UUID id, String legalName, String taxId, Instant submittedAt) {}

  private final JdbcClient jdbc;

  CompanyStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  Optional<CompanyCase> findByOwner(UUID ownerId) {
    return jdbc.sql("SELECT * FROM company_verifications WHERE owner_id = :o").param("o", ownerId)
        .query((rs, i) -> map(rs)).optional();
  }

  Optional<CompanyCase> findById(UUID id) {
    return jdbc.sql("SELECT * FROM company_verifications WHERE id = :id").param("id", id)
        .query((rs, i) -> map(rs)).optional();
  }

  void save(CompanyCase c, Instant now) {
    try {
      jdbc.sql("INSERT INTO company_verifications (id, owner_id, status, legal_name, tax_id, registry_number,"
              + " representative_name, consent_version, consent_at, attempt, submitted_at, decided_at, decided_by,"
              + " reject_reason, reviewer_note, valid_until, created_at, updated_at) VALUES (:id, :owner, :status,"
              + " :legal, :tax, :registry, :rep, :cv, :ca, :attempt, :submitted, :decided, :by, :reason, :note,"
              + " :valid, :created, :now) ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status,"
              + " legal_name = EXCLUDED.legal_name, tax_id = EXCLUDED.tax_id, registry_number = EXCLUDED.registry_number,"
              + " representative_name = EXCLUDED.representative_name, consent_version = EXCLUDED.consent_version,"
              + " consent_at = EXCLUDED.consent_at, attempt = EXCLUDED.attempt, submitted_at = EXCLUDED.submitted_at,"
              + " decided_at = EXCLUDED.decided_at, decided_by = EXCLUDED.decided_by,"
              + " reject_reason = EXCLUDED.reject_reason, reviewer_note = EXCLUDED.reviewer_note,"
              + " valid_until = EXCLUDED.valid_until, updated_at = EXCLUDED.updated_at")
          .param("id", c.id).param("owner", c.ownerId).param("status", c.status.name())
          .param("legal", c.details == null ? null : c.details.legalName())
          .param("tax", c.details == null ? null : c.details.taxId())
          .param("registry", c.details == null ? null : c.details.registryNumber())
          .param("rep", c.details == null ? null : c.details.representativeName())
          .param("cv", c.consentVersion).param("ca", ts(c.consentAt)).param("attempt", c.attempt)
          .param("submitted", ts(c.submittedAt)).param("decided", ts(c.decidedAt)).param("by", c.decidedBy)
          .param("reason", c.rejectReason).param("note", c.reviewerNote).param("valid", ts(c.validUntil))
          .param("created", ts(c.createdAt)).param("now", ts(now)).update();
    } catch (DuplicateKeyException e) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "This company is already registered",
          List.of(new FieldIssue("taxId", "TAX_ID_ALREADY_USED")));
    }
  }

  List<Doc> documents(UUID caseId) {
    return jdbc.sql("SELECT * FROM company_documents WHERE verification_id = :c ORDER BY kind").param("c", caseId)
        .query((rs, i) -> new Doc(rs.getObject("id", UUID.class), rs.getObject("verification_id", UUID.class),
            rs.getString("kind"), rs.getString("file_name"), rs.getString("content_type"), rs.getLong("size_bytes"),
            rs.getString("storage_key"), rs.getString("wrapped_key"), instant(rs, "uploaded_at")))
        .list();
  }

  Optional<Doc> document(UUID caseId, String kind) {
    return documents(caseId).stream().filter(d -> d.kind().equals(kind)).findFirst();
  }

  /** Adds the document, replacing the one of the same kind. */
  void saveDocument(Doc d) {
    jdbc.sql("DELETE FROM company_documents WHERE verification_id = :c AND kind = :k")
        .param("c", d.caseId()).param("k", d.kind()).update();
    jdbc.sql("INSERT INTO company_documents (id, verification_id, kind, file_name, content_type, size_bytes,"
            + " storage_key, wrapped_key, uploaded_at) VALUES (:id, :c, :k, :n, :t, :s, :key, :wrapped, :at)")
        .param("id", d.id()).param("c", d.caseId()).param("k", d.kind()).param("n", d.fileName())
        .param("t", d.contentType()).param("s", d.sizeBytes()).param("key", d.storageKey())
        .param("wrapped", d.wrappedKey()).param("at", ts(d.uploadedAt())).update();
  }

  void deleteDocuments(UUID caseId) {
    jdbc.sql("DELETE FROM company_documents WHERE verification_id = :c").param("c", caseId).update();
  }

  List<QueueRow> queue(String status, Instant decidedSince) {
    String where = decidedSince == null ? "status = :status" : "status IN ('APPROVED', 'REJECTED') AND decided_at >= :since";
    var statement = jdbc.sql("SELECT id, legal_name, tax_id, submitted_at FROM company_verifications WHERE " + where
        + " ORDER BY submitted_at, id");
    statement = decidedSince == null ? statement.param("status", status) : statement.param("since", ts(decidedSince));
    return statement.query((rs, i) -> new QueueRow(rs.getObject("id", UUID.class), rs.getString("legal_name"),
        rs.getString("tax_id"), instant(rs, "submitted_at"))).list();
  }

  /** Cases decided before the cutoff whose documents are still stored. */
  List<UUID> decidedBeforeWithDocuments(Instant cutoff) {
    return jdbc.sql("SELECT c.id FROM company_verifications c WHERE c.decided_at < :cutoff"
            + " AND EXISTS (SELECT 1 FROM company_documents d WHERE d.verification_id = c.id)")
        .param("cutoff", ts(cutoff)).query(UUID.class).list();
  }

  private static CompanyCase map(java.sql.ResultSet rs) throws java.sql.SQLException {
    CompanyRules.Details details = rs.getString("legal_name") == null ? null : new CompanyRules.Details(
        rs.getString("legal_name"), rs.getString("tax_id"), rs.getString("registry_number"),
        rs.getString("representative_name"));
    return new CompanyCase(rs.getObject("id", UUID.class), rs.getObject("owner_id", UUID.class),
        CompanyCase.Status.valueOf(rs.getString("status")), details, rs.getString("consent_version"),
        instant(rs, "consent_at"), rs.getInt("attempt"), instant(rs, "submitted_at"), instant(rs, "decided_at"),
        rs.getObject("decided_by", UUID.class), rs.getString("reject_reason"), rs.getString("reviewer_note"),
        instant(rs, "valid_until"), instant(rs, "created_at"));
  }
}
