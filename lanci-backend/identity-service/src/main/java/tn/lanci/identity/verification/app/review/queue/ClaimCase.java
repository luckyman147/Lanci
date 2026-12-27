package tn.lanci.identity.verification.app.review.queue;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.CaseView;
import tn.lanci.identity.verification.app.port.VerificationPorts.AccountDirectory;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** The reviewer takes a case for 15 minutes; nobody else can decide it meanwhile. */
@Service
@Transactional
public class ClaimCase {

  private final CaseRepository cases;
  private final AccountDirectory accounts;
  private final AuditTrail audit;
  private final StatusViews views;
  private final Clock clock;

  ClaimCase(CaseRepository cases, AccountDirectory accounts, AuditTrail audit, StatusViews views, Clock clock) {
    this.cases = cases;
    this.accounts = accounts;
    this.audit = audit;
    this.views = views;
    this.clock = clock;
  }

  public CaseView execute(UUID caseId, UUID reviewerId, boolean fullCin) {
    VerificationCase c = cases.findById(caseId).orElseThrow(() ->
        new VerificationException(VerificationError.NOT_FOUND, "Case not found"));
    Instant now = clock.instant();
    c.claim(reviewerId, accounts.find(reviewerId).displayName(), now);
    cases.save(c, now);
    audit.record(c.id(), reviewerId, "CLAIMED", Map.of(), now);
    return views.reviewer(c, fullCin, now);
  }
}
