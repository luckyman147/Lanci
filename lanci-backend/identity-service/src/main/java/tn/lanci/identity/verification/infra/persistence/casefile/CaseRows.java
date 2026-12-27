package tn.lanci.identity.verification.infra.persistence.casefile;

import static tn.lanci.identity.verification.infra.persistence.support.Sql.instant;
import static tn.lanci.identity.verification.infra.persistence.support.Sql.ts;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.casefile.parts.Claim;
import tn.lanci.identity.verification.domain.casefile.parts.Consent;
import tn.lanci.identity.verification.domain.casefile.parts.Decision;
import tn.lanci.identity.verification.domain.cin.SealedCin;
import tn.lanci.identity.verification.domain.details.StudentDetails;
import tn.lanci.identity.verification.domain.status.CaseStatus;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** Moves a case between the aggregate and the {@code verification_cases} row. */
final class CaseRows {

  private CaseRows() {}

  static VerificationCase read(ResultSet rs, int row) throws SQLException {
    StudentDetails details = rs.getString("full_name") == null ? null : new StudentDetails(
        rs.getString("full_name"), null, rs.getObject("birth_date", LocalDate.class), rs.getString("phone"),
        rs.getString("school"), rs.getString("field_of_study"), rs.getString("student_number"),
        rs.getString("academic_year"), rs.getObject("card_expiry", LocalDate.class));
    SealedCin cin = rs.getString("cin_encrypted") == null ? null : new SealedCin(
        rs.getString("cin_encrypted"), rs.getString("cin_hash"), rs.getString("cin_last_digits"));
    Consent consent = rs.getString("consent_version") == null ? null
        : new Consent(rs.getString("consent_version"), instant(rs, "consent_at"));
    String reason = rs.getString("reject_reason");
    Decision decision = instant(rs, "decided_at") == null ? null : new Decision(
        rs.getObject("decided_by", UUID.class), instant(rs, "decided_at"),
        reason == null ? null : RejectReason.valueOf(reason), rs.getString("reviewer_note"));
    Claim claim = rs.getObject("claimed_by", UUID.class) == null ? null : new Claim(
        rs.getObject("claimed_by", UUID.class), rs.getString("claimed_by_name"), instant(rs, "claimed_until"));
    return new VerificationCase(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
        CaseStatus.valueOf(rs.getString("status")), details, cin, consent,
        rs.getInt("attempt"), rs.getInt("rejection_count"), rs.getBoolean("escalated"),
        instant(rs, "submitted_at"), decision, claim);
  }

  static Map<String, Object> write(VerificationCase c, Instant now) {
    Map<String, Object> p = new HashMap<>();
    p.put("id", c.id());
    p.put("student", c.studentId());
    p.put("status", c.status().name());
    StudentDetails d = c.details();
    p.put("fullName", d == null ? null : d.fullName());
    p.put("birth", d == null ? null : d.birthDate());
    p.put("phone", d == null ? null : d.phone());
    p.put("school", d == null ? null : d.school());
    p.put("field", d == null ? null : d.fieldOfStudy());
    p.put("number", d == null ? null : d.studentNumber());
    p.put("year", d == null ? null : d.academicYear());
    p.put("expiry", d == null ? null : d.cardExpiry());
    p.put("cinEnc", c.cin() == null ? null : c.cin().encrypted());
    p.put("cinHash", c.cin() == null ? null : c.cin().hash());
    p.put("cinLast", c.cin() == null ? null : c.cin().lastDigits());
    p.put("consentVersion", c.consent() == null ? null : c.consent().version());
    p.put("consentAt", c.consent() == null ? null : ts(c.consent().at()));
    p.put("attempt", c.attempt());
    p.put("rejections", c.rejectionCount());
    p.put("escalated", c.escalated());
    p.put("submittedAt", ts(c.submittedAt()));
    Decision x = c.decision();
    p.put("decidedAt", x == null ? null : ts(x.at()));
    p.put("decidedBy", x == null ? null : x.reviewerId());
    p.put("reason", x == null || x.reason() == null ? null : x.reason().name());
    p.put("note", x == null ? null : x.note());
    Claim k = c.claim();
    p.put("claimedBy", k == null ? null : k.reviewerId());
    p.put("claimedName", k == null ? null : k.reviewerName());
    p.put("claimedUntil", k == null ? null : ts(k.until()));
    p.put("created", ts(now));
    p.put("now", ts(now));
    return p;
  }
}
