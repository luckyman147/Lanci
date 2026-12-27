package tn.lanci.identity.verification.app.review.decision;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.port.VerificationPorts.Account;
import tn.lanci.identity.verification.app.port.VerificationPorts.AccountDirectory;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.status.RejectReason;
import tn.lanci.identity.inbox.InboxService;
import tn.lanci.platform.outbox.Outbox;

/**
 * V-05: approve, reject with a reason, or escalate. Only the reviewer holding the case can act. The
 * decision, its audit row and the {@code verification.decided} event commit together.
 */
@Service
@Transactional
public class DecideCase {

  private final CaseRepository cases;
  private final AccountDirectory accounts;
  private final AuditTrail audit;
  private final Outbox outbox;
  private final InboxService inbox;
  private final Clock clock;

  DecideCase(CaseRepository cases, AccountDirectory accounts, AuditTrail audit, Outbox outbox, InboxService inbox,
      Clock clock) {
    this.cases = cases;
    this.accounts = accounts;
    this.audit = audit;
    this.outbox = outbox;
    this.inbox = inbox;
    this.clock = clock;
  }

  public void approve(UUID caseId, UUID reviewerId) {
    VerificationCase c = load(caseId);
    Instant now = clock.instant();
    c.approve(reviewerId, now);
    finish(c, reviewerId, "APPROVED", null, null, now);
  }

  public void reject(UUID caseId, UUID reviewerId, RejectReason reason, String note) {
    if (reason == null) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "A reason is required",
          java.util.List.of(new VerificationException.FieldIssue("reason", "REQUIRED")));
    }
    VerificationCase c = load(caseId);
    Instant now = clock.instant();
    c.reject(reviewerId, reason, note == null || note.isBlank() ? null : note.trim(), now);
    finish(c, reviewerId, "REJECTED", reason, c.decision().note(), now);
  }

  public void escalate(UUID caseId, UUID reviewerId, String note) {
    VerificationCase c = load(caseId);
    Instant now = clock.instant();
    c.escalate(reviewerId, now);
    cases.save(c, now);
    audit.record(c.id(), reviewerId, "ESCALATED", note == null ? Map.of() : Map.of("note", note), now);
  }

  private VerificationCase load(UUID caseId) {
    return cases.findById(caseId).orElseThrow(() ->
        new VerificationException(VerificationError.NOT_FOUND, "Case not found"));
  }

  private void finish(VerificationCase c, UUID reviewerId, String action, RejectReason reason,
      String note, Instant now) {
    cases.save(c, now);
    Map<String, Object> detail = new HashMap<>();
    if (reason != null) {
      detail.put("reason", reason.name());
    }
    audit.record(c.id(), reviewerId, action, detail, now);
    Account student = accounts.find(c.studentId());
    Map<String, Object> event = new HashMap<>(detail);
    event.put("studentId", c.studentId().toString());
    event.put("decision", action);
    event.put("email", student.email());
    event.put("firstName", student.firstName());
    event.put("locale", student.locale());
    outbox.append("verification.decided", event, Map.of());
    inbox.add(c.studentId(), "VERIFICATION", "VERIFICATION_" + action, Map.of(), null);
  }
}
