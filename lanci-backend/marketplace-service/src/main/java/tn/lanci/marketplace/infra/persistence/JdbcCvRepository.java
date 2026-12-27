package tn.lanci.marketplace.infra.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.port.PortfolioPorts.CvRepository;
import tn.lanci.marketplace.app.port.PortfolioPorts.StudentCv;

@Repository
public class JdbcCvRepository implements CvRepository {

  private final JdbcClient jdbc;

  JdbcCvRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<StudentCv> find(UUID studentId) {
    return jdbc.sql("SELECT id, file_name, size_bytes, uploaded_at FROM student_cvs WHERE student_id = :s")
        .param("s", studentId)
        .query((rs, i) -> new StudentCv(rs.getObject("id", UUID.class), rs.getString("file_name"),
            rs.getInt("size_bytes"), rs.getTimestamp("uploaded_at").toInstant()))
        .optional();
  }

  @Override
  public Optional<UUID> replace(UUID studentId, StudentCv cv) {
    Optional<UUID> previous = jdbc.sql("SELECT id FROM student_cvs WHERE student_id = :s FOR UPDATE")
        .param("s", studentId).query((rs, i) -> rs.getObject("id", UUID.class)).optional();
    jdbc.sql("INSERT INTO student_cvs (student_id, id, file_name, size_bytes, uploaded_at)"
            + " VALUES (:s, :id, :name, :size, :at)"
            + " ON CONFLICT (student_id) DO UPDATE SET id = EXCLUDED.id, file_name = EXCLUDED.file_name,"
            + " size_bytes = EXCLUDED.size_bytes, uploaded_at = EXCLUDED.uploaded_at")
        .param("s", studentId).param("id", cv.id()).param("name", cv.fileName()).param("size", cv.sizeBytes())
        .param("at", Timestamp.from(cv.uploadedAt())).update();
    return previous;
  }

  @Override
  public Optional<UUID> remove(UUID studentId) {
    Optional<UUID> previous = jdbc.sql("SELECT id FROM student_cvs WHERE student_id = :s FOR UPDATE")
        .param("s", studentId).query((rs, i) -> rs.getObject("id", UUID.class)).optional();
    jdbc.sql("DELETE FROM student_cvs WHERE student_id = :s").param("s", studentId).update();
    return previous;
  }
}
