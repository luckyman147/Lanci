package tn.lanci.identity.verification.app.student.send;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.status.CaseStatus;

/**
 * "Fix and submit again" after a refusal, or a new verification after the card expired. After a
 * refusal the files stay so the student replaces only what was wrong; after an expiry the old card
 * is worthless, so every file goes.
 */
@Service
@Transactional
public class RestartCase {

  private final CaseRepository cases;
  private final DocumentRepository documents;
  private final DocumentStorage storage;
  private final AuditTrail audit;
  private final StatusViews views;
  private final Clock clock;

  RestartCase(CaseRepository cases, DocumentRepository documents, DocumentStorage storage,
      AuditTrail audit, StatusViews views, Clock clock) {
    this.cases = cases;
    this.documents = documents;
    this.storage = storage;
    this.audit = audit;
    this.views = views;
    this.clock = clock;
  }

  public StatusView execute(UUID studentId) {
    VerificationCase c = cases.findByStudent(studentId).orElseThrow(() ->
        new VerificationException(VerificationError.WRONG_STATE, "Nothing to start again"));
    CaseStatus before = c.status();
    c.restart();
    if (before == CaseStatus.EXPIRED) {
      documents.findByCase(c.id()).forEach(d -> storage.delete(d.storageKey()));
      documents.deleteAll(c.id());
    }
    Instant now = clock.instant();
    cases.save(c, now);
    audit.record(c.id(), studentId, "RESTARTED", Map.of("from", before.name()), now);
    return views.student(c);
  }
}
