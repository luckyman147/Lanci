package tn.lanci.identity.verification.app.student.send;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.CinVault;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.app.student.draft.SaveDetails;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.details.StudentDetails;
import tn.lanci.identity.verification.domain.document.StoredDocument;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

/** Sends the case to the reviewers once the details, the three files and the consent are in. */
@Service
@Transactional
public class SubmitCase {

  private final CaseRepository cases;
  private final DocumentRepository documents;
  private final SaveDetails details;
  private final CinVault vault;
  private final AuditTrail audit;
  private final StatusViews views;
  private final Clock clock;

  @SuppressWarnings("java:S107")
  SubmitCase(CaseRepository cases, DocumentRepository documents, SaveDetails details, CinVault vault,
      AuditTrail audit, StatusViews views, Clock clock) {
    this.cases = cases;
    this.documents = documents;
    this.details = details;
    this.vault = vault;
    this.audit = audit;
    this.views = views;
    this.clock = clock;
  }

  public StatusView execute(UUID studentId) {
    VerificationCase c = cases.findByStudent(studentId).orElseThrow(() ->
        new VerificationException(VerificationError.VALIDATION_FAILED, "Nothing to send yet",
            List.of(new FieldIssue("details", "DETAILS_REQUIRED"))));
    List<FieldIssue> issues = new ArrayList<>();
    if (c.details() == null) {
      issues.add(new FieldIssue("details", "DETAILS_REQUIRED"));
    } else {
      // dates move on: the card may have expired since the draft was saved
      StudentDetails d = c.details();
      StudentDetails full = new StudentDetails(d.fullName(), vault.open(c.cin()), d.birthDate(), d.phone(),
          d.school(), d.fieldOfStudy(), d.studentNumber(), d.academicYear(), d.cardExpiry());
      issues.addAll(details.problems(studentId, full));
    }
    if (c.consent() == null) {
      issues.add(new FieldIssue("consent", "CONSENT_REQUIRED"));
    }
    Set<DocumentKind> missing = EnumSet.allOf(DocumentKind.class);
    documents.findByCase(c.id()).stream().map(StoredDocument::kind).forEach(missing::remove);
    missing.forEach(kind -> issues.add(new FieldIssue(kind.name(), "MISSING_DOCUMENT")));
    if (!issues.isEmpty()) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "The case is not complete", issues);
    }
    Instant now = clock.instant();
    c.submit(now);
    cases.save(c, now);
    audit.record(c.id(), studentId, "SUBMITTED", Map.of("attempt", c.attempt()), now);
    return views.student(c);
  }
}
