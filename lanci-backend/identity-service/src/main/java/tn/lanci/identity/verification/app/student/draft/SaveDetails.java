package tn.lanci.identity.verification.app.student.draft;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.DetailsCommand;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.port.VerificationPorts.Account;
import tn.lanci.identity.verification.app.port.VerificationPorts.AccountDirectory;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.CinVault;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.details.DetailsRules;
import tn.lanci.identity.verification.domain.details.StudentDetails;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

/** V-03: the form is checked field by field and saved as a draft. */
@Service
@Transactional
public class SaveDetails {

  private final CaseRepository cases;
  private final AccountDirectory accounts;
  private final CinVault vault;
  private final StatusViews views;
  private final Clock clock;

  SaveDetails(CaseRepository cases, AccountDirectory accounts, CinVault vault, StatusViews views,
      Clock clock) {
    this.cases = cases;
    this.accounts = accounts;
    this.vault = vault;
    this.views = views;
    this.clock = clock;
  }

  /** The problems of a form, including the ones that need the database (the CIN used elsewhere). */
  public List<FieldIssue> problems(UUID studentId, StudentDetails details) {
    Account account = accounts.find(studentId);
    Instant now = clock.instant();
    List<FieldIssue> issues = new ArrayList<>(
        DetailsRules.validate(details, account.firstName(), account.lastName(), DetailsRules.today(now)));
    boolean cinOk = issues.stream().noneMatch(i -> i.field().equals("cin"));
    if (cinOk && cases.cinHeldByAnother(vault.hash(details.cin()), studentId)) {
      issues.add(new FieldIssue("cin", "CIN_ALREADY_USED"));
    }
    return issues;
  }

  public StatusView execute(UUID studentId, DetailsCommand c) {
    StudentDetails details = new StudentDetails(trim(c.fullName()), trim(c.cin()), c.birthDate(),
        trim(c.phone()), trim(c.school()), trim(c.fieldOfStudy()), trim(c.studentNumber()),
        DetailsRules.normalizeYear(trim(c.academicYear())), c.cardExpiry());
    List<FieldIssue> issues = problems(studentId, details);
    if (!issues.isEmpty()) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    Instant now = clock.instant();
    VerificationCase draft = cases.findByStudent(studentId)
        .orElseGet(() -> VerificationCase.start(UUID.randomUUID(), studentId));
    draft.saveDetails(details, vault.seal(details.cin()));
    cases.save(draft, now);
    return views.student(draft);
  }

  private static String trim(String value) {
    return value == null ? null : value.trim();
  }
}
