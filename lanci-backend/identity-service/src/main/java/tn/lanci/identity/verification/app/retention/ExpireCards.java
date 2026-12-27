package tn.lanci.identity.verification.app.retention;

import java.time.Clock;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.domain.details.DetailsRules;

/** An approved student whose card has run out is no longer verified: the case becomes EXPIRED. */
@Service
public class ExpireCards {

  private final CaseRepository cases;
  private final AuditTrail audit;
  private final Clock clock;

  ExpireCards(CaseRepository cases, AuditTrail audit, Clock clock) {
    this.cases = cases;
    this.audit = audit;
    this.clock = clock;
  }

  /** @return how many cases expired */
  @Transactional
  public int execute() {
    var now = clock.instant();
    var today = DetailsRules.today(now);
    int expired = 0;
    for (var c : cases.approvedWithCardExpiringBy(today)) {
      if (c.expireIfCardRunOut(today)) {
        cases.save(c, now);
        audit.record(c.id(), c.studentId(), "EXPIRED", Map.of(), now);
        expired++;
      }
    }
    return expired;
  }
}
