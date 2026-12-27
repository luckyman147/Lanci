package tn.lanci.identity.verification.app.review.queue;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.CaseView;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** The form data and automatic checks of one case. Documents are opened separately and logged. */
@Service
@Transactional(readOnly = true)
public class CaseDetail {

  private final CaseRepository cases;
  private final StatusViews views;
  private final Clock clock;

  CaseDetail(CaseRepository cases, StatusViews views, Clock clock) {
    this.cases = cases;
    this.views = views;
    this.clock = clock;
  }

  public CaseView of(UUID caseId, boolean fullCin) {
    return cases.findById(caseId).map(c -> views.reviewer(c, fullCin, clock.instant()))
        .orElseThrow(() -> new VerificationException(VerificationError.NOT_FOUND, "Case not found"));
  }
}
