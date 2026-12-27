package tn.lanci.identity.verification.app.student.draft;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.config.VerificationProperties;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** V-10: the student accepts the privacy notice, and the version and date are kept. */
@Service
@Transactional
public class AcceptConsent {

  private final CaseRepository cases;
  private final AuditTrail audit;
  private final StatusViews views;
  private final VerificationProperties props;
  private final Clock clock;

  AcceptConsent(CaseRepository cases, AuditTrail audit, StatusViews views,
      VerificationProperties props, Clock clock) {
    this.cases = cases;
    this.audit = audit;
    this.views = views;
    this.props = props;
    this.clock = clock;
  }

  public StatusView execute(UUID studentId, String version) {
    if (!props.privacyVersion().equals(version)) {
      throw new VerificationException(VerificationError.CONSENT_REQUIRED,
          "Accept the current privacy notice (version " + props.privacyVersion() + ")");
    }
    Instant now = clock.instant();
    VerificationCase c = cases.findByStudent(studentId)
        .orElseGet(() -> VerificationCase.start(UUID.randomUUID(), studentId));
    c.acceptConsent(version, now);
    cases.save(c, now);
    audit.record(c.id(), studentId, "CONSENT_ACCEPTED", Map.of("version", version), now);
    return views.student(c);
  }
}
