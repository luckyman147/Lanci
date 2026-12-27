package tn.lanci.identity.verification.app.student.view;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.StudentStanding;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.details.DetailsRules;
import tn.lanci.identity.verification.domain.status.CaseStatus;

/**
 * The answer other services ask live (architecture v1.3, 4.2): is this student verified right now?
 * An approved case whose card ran out yesterday already counts as not verified.
 */
@Service
@Transactional(readOnly = true)
public class StandingQuery {

  private final CaseRepository cases;
  private final Clock clock;

  StandingQuery(CaseRepository cases, Clock clock) {
    this.cases = cases;
    this.clock = clock;
  }

  public StudentStanding of(UUID studentId) {
    var today = DetailsRules.today(clock.instant());
    VerificationCase c = cases.findByStudent(studentId).orElse(null);
    if (c == null) {
      return new StudentStanding(studentId, false, "NOT_STARTED", null, null, null, null);
    }
    boolean verified = c.status() == CaseStatus.APPROVED && c.details().cardExpiry().isAfter(today);
    String status = c.status() == CaseStatus.APPROVED && !verified ? "EXPIRED" : c.status().name();
    var d = c.details();
    return new StudentStanding(studentId, verified, status, verified ? d.fullName() : null,
        verified ? d.school() : null, verified ? d.fieldOfStudy() : null, verified ? d.cardExpiry() : null);
  }
}
