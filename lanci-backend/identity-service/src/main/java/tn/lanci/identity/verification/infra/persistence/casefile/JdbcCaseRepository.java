package tn.lanci.identity.verification.infra.persistence.casefile;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueCounts;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueRow;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueTab;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

@Repository
public class JdbcCaseRepository implements CaseRepository {

  private static final String UPSERT = """
      INSERT INTO verification_cases (id, student_id, status, full_name, cin_encrypted, cin_hash,
        cin_last_digits, birth_date, phone, school, field_of_study, student_number, academic_year,
        card_expiry, consent_version, consent_at, attempt, rejection_count, escalated, submitted_at,
        decided_at, decided_by, reject_reason, reviewer_note, claimed_by, claimed_by_name, claimed_until,
        created_at, updated_at)
      VALUES (:id, :student, :status, :fullName, :cinEnc, :cinHash, :cinLast, :birth, :phone, :school,
        :field, :number, :year, :expiry, :consentVersion, :consentAt, :attempt, :rejections, :escalated,
        :submittedAt, :decidedAt, :decidedBy, :reason, :note, :claimedBy, :claimedName, :claimedUntil,
        :created, :now)
      ON CONFLICT (id) DO UPDATE SET status = EXCLUDED.status, full_name = EXCLUDED.full_name,
        cin_encrypted = EXCLUDED.cin_encrypted, cin_hash = EXCLUDED.cin_hash,
        cin_last_digits = EXCLUDED.cin_last_digits, birth_date = EXCLUDED.birth_date,
        phone = EXCLUDED.phone, school = EXCLUDED.school, field_of_study = EXCLUDED.field_of_study,
        student_number = EXCLUDED.student_number, academic_year = EXCLUDED.academic_year,
        card_expiry = EXCLUDED.card_expiry, consent_version = EXCLUDED.consent_version,
        consent_at = EXCLUDED.consent_at, attempt = EXCLUDED.attempt,
        rejection_count = EXCLUDED.rejection_count, escalated = EXCLUDED.escalated,
        submitted_at = EXCLUDED.submitted_at, decided_at = EXCLUDED.decided_at,
        decided_by = EXCLUDED.decided_by, reject_reason = EXCLUDED.reject_reason,
        reviewer_note = EXCLUDED.reviewer_note, claimed_by = EXCLUDED.claimed_by,
        claimed_by_name = EXCLUDED.claimed_by_name, claimed_until = EXCLUDED.claimed_until,
        updated_at = EXCLUDED.updated_at
      """;

  private final JdbcClient jdbc;
  private final CaseQueue queue;

  JdbcCaseRepository(JdbcClient jdbc, CaseQueue queue) {
    this.jdbc = jdbc;
    this.queue = queue;
  }

  @Override
  public Optional<VerificationCase> findById(UUID id) {
    return jdbc.sql("SELECT * FROM verification_cases WHERE id = :id").param("id", id)
        .query(CaseRows::read).optional();
  }

  @Override
  public Optional<VerificationCase> findByStudent(UUID studentId) {
    return jdbc.sql("SELECT * FROM verification_cases WHERE student_id = :s").param("s", studentId)
        .query(CaseRows::read).optional();
  }

  @Override
  public void save(VerificationCase c, Instant now) {
    try {
      jdbc.sql(UPSERT).params(CaseRows.write(c, now)).update();
    } catch (DuplicateKeyException e) {
      if (String.valueOf(e.getMessage()).contains("uq_verification_cin_live")) {
        throw new VerificationException(VerificationError.VALIDATION_FAILED, "This CIN is already in use",
            List.of(new FieldIssue("cin", "CIN_ALREADY_USED")));
      }
      throw e;
    }
  }

  @Override
  public boolean cinHeldByAnother(String cinHash, UUID studentId) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM verification_cases WHERE cin_hash = :h"
            + " AND student_id <> :s AND status IN ('PENDING', 'APPROVED'))")
        .param("h", cinHash).param("s", studentId).query(Boolean.class).single();
  }

  @Override
  public List<QueueRow> queue(QueueTab tab, String nameSearch, String cinHash, Instant dayStart) {
    return queue.list(tab, nameSearch, cinHash, dayStart);
  }

  @Override
  public QueueCounts counts(Instant dayStart) {
    return queue.counts(dayStart);
  }

  @Override
  public List<VerificationCase> approvedWithCardExpiringBy(LocalDate day) {
    return jdbc.sql("SELECT * FROM verification_cases WHERE status = 'APPROVED' AND card_expiry <= :d")
        .param("d", day).query(CaseRows::read).list();
  }

  @Override
  public List<VerificationCase> decidedBeforeWithDocuments(Instant cutoff) {
    return jdbc.sql("SELECT c.* FROM verification_cases c WHERE c.decided_at < :cutoff"
            + " AND EXISTS (SELECT 1 FROM verification_documents d WHERE d.case_id = c.id)")
        .param("cutoff", Timestamp.from(cutoff)).query(CaseRows::read).list();
  }
}
