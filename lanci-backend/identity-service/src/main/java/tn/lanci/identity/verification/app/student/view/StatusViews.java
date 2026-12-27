package tn.lanci.identity.verification.app.student.view;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.VerificationModels.CaseView;
import tn.lanci.identity.verification.app.VerificationModels.CheckView;
import tn.lanci.identity.verification.app.VerificationModels.ClaimView;
import tn.lanci.identity.verification.app.VerificationModels.ConsentView;
import tn.lanci.identity.verification.app.VerificationModels.DecisionView;
import tn.lanci.identity.verification.app.VerificationModels.DetailsView;
import tn.lanci.identity.verification.app.VerificationModels.DocumentView;
import tn.lanci.identity.verification.app.VerificationModels.OcrView;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.config.VerificationProperties;
import tn.lanci.identity.verification.app.port.VerificationPorts.CinVault;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.details.StudentDetails;
import tn.lanci.identity.verification.domain.status.CaseStatus;

/** Turns a case into what the student, or a reviewer, is allowed to see. */
@Component
public class StatusViews {

  /** The automatic checks of the mockup (O04). A case cannot be submitted unless all pass. */
  static final List<String> CHECKS =
      List.of("CIN_FORMAT", "CARD_VALID", "NAME_MATCHES", "PHOTOS_SHARP", "CIN_UNIQUE");

  private final CinVault vault;
  private final DocumentRepository documents;
  private final VerificationProperties props;

  StatusViews(CinVault vault, DocumentRepository documents, VerificationProperties props) {
    this.vault = vault;
    this.documents = documents;
    this.props = props;
  }

  public StatusView notStarted() {
    return new StatusView("NOT_STARTED", 0, VerificationCase.REJECTIONS_BEFORE_SENIOR,
        props.privacyVersion(), null, List.of(), null, null, null, null);
  }

  public StatusView student(VerificationCase c) {
    var decision = c.decision() == null || !c.status().isDecided() ? null
        : new DecisionView(c.decision().reason() == null ? null : c.decision().reason().name(),
            c.decision().note(), c.decision().at());
    var consent = c.consent() == null ? null : new ConsentView(c.consent().version(), c.consent().at());
    var validUntil = c.status() == CaseStatus.APPROVED && c.details() != null
        ? c.details().cardExpiry() : null;
    return new StatusView(c.status().name(), c.attempt(), VerificationCase.REJECTIONS_BEFORE_SENIOR,
        props.privacyVersion(), details(c, true), documents(c.id()), consent, c.submittedAt(),
        decision, validUntil);
  }

  public CaseView reviewer(VerificationCase c, boolean fullCin, Instant now) {
    var claim = c.activeClaim(now);
    return new CaseView(c.id(), c.status().name(), c.attempt(), c.escalated(), c.submittedAt(),
        details(c, fullCin), documents(c.id()), CHECKS.stream().map(code -> new CheckView(code, true)).toList(),
        claim == null ? null : new ClaimView(claim.reviewerId(), claim.reviewerName(), claim.until()));
  }

  public List<DocumentView> documents(UUID caseId) {
    return documents.findByCase(caseId).stream().map(d -> new DocumentView(d.kind(), d.fileName(),
        d.contentType(), d.sizeBytes(), d.uploadedAt(),
        d.ocr() == null ? null : new OcrView(d.ocr().status(), d.ocr().nameFound(), d.ocr().cinFound()))).toList();
  }

  private DetailsView details(VerificationCase c, boolean fullCin) {
    StudentDetails d = c.details();
    if (d == null) {
      return null;
    }
    String cin = c.cin() == null ? null : fullCin ? vault.open(c.cin()) : "****" + c.cin().lastDigits();
    return new DetailsView(d.fullName(), cin, d.birthDate(), d.phone(), d.school(), d.fieldOfStudy(),
        d.studentNumber(), d.academicYear(), d.cardExpiry());
  }
}
