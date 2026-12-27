package tn.lanci.identity.verification.app.student.view;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;

/** V-06: the student always sees where the verification stands. */
@Service
@Transactional(readOnly = true)
public class StudentStatus {

  private final CaseRepository cases;
  private final StatusViews views;

  StudentStatus(CaseRepository cases, StatusViews views) {
    this.cases = cases;
    this.views = views;
  }

  public StatusView of(UUID studentId) {
    return cases.findByStudent(studentId).map(views::student).orElseGet(views::notStarted);
  }
}
