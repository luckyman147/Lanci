package tn.lanci.identity.verification.app;

import java.util.UUID;
import org.springframework.stereotype.Service;
import tn.lanci.identity.verification.app.VerificationModels.CaseView;
import tn.lanci.identity.verification.app.VerificationModels.DetailsCommand;
import tn.lanci.identity.verification.app.VerificationModels.OpenedDocument;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.VerificationModels.StudentStanding;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueTab;
import tn.lanci.identity.verification.app.review.decision.DecideCase;
import tn.lanci.identity.verification.app.review.decision.OpenDocument;
import tn.lanci.identity.verification.app.review.queue.CaseDetail;
import tn.lanci.identity.verification.app.review.queue.ClaimCase;
import tn.lanci.identity.verification.app.review.queue.ReviewQueue;
import tn.lanci.identity.verification.app.student.draft.AcceptConsent;
import tn.lanci.identity.verification.app.student.draft.SaveDetails;
import tn.lanci.identity.verification.app.student.draft.UploadDocument;
import tn.lanci.identity.verification.app.student.send.RestartCase;
import tn.lanci.identity.verification.app.student.send.SubmitCase;
import tn.lanci.identity.verification.app.student.view.StandingQuery;
import tn.lanci.identity.verification.app.student.view.StudentStatus;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** Delegates each call to its use case; it holds no rules of its own. */
@Service
public class VerificationApplicationService implements VerificationFacade {

  private final StudentStatus status;
  private final SaveDetails details;
  private final AcceptConsent consent;
  private final UploadDocument upload;
  private final SubmitCase submit;
  private final RestartCase restart;
  private final ReviewQueue queue;
  private final CaseDetail caseDetail;
  private final ClaimCase claim;
  private final OpenDocument open;
  private final DecideCase decide;
  private final StandingQuery standing;

  @SuppressWarnings("java:S107")
  VerificationApplicationService(StudentStatus status, SaveDetails details, AcceptConsent consent,
      UploadDocument upload, SubmitCase submit, RestartCase restart, ReviewQueue queue,
      CaseDetail caseDetail, ClaimCase claim, OpenDocument open, DecideCase decide,
      StandingQuery standing) {
    this.status = status;
    this.details = details;
    this.consent = consent;
    this.upload = upload;
    this.submit = submit;
    this.restart = restart;
    this.queue = queue;
    this.caseDetail = caseDetail;
    this.claim = claim;
    this.open = open;
    this.decide = decide;
    this.standing = standing;
  }

  @Override public StatusView status(UUID id) { return status.of(id); }

  @Override public StatusView saveDetails(UUID id, DetailsCommand c) { return details.execute(id, c); }

  @Override public StatusView acceptConsent(UUID id, String version) { return consent.execute(id, version); }

  @Override
  public StatusView upload(UUID id, DocumentKind kind, String fileName, byte[] bytes) {
    return upload.execute(id, kind, fileName, bytes);
  }

  @Override public StatusView submit(UUID id) { return submit.execute(id); }

  @Override public StatusView restart(UUID id) { return restart.execute(id); }

  @Override public ReviewQueue.Page queue(QueueTab tab, String search) { return queue.list(tab, search); }

  @Override public CaseView caseDetail(UUID id, boolean fullCin) { return caseDetail.of(id, fullCin); }

  @Override
  public CaseView claim(UUID id, UUID reviewerId, boolean fullCin) {
    return claim.execute(id, reviewerId, fullCin);
  }

  @Override
  public OpenedDocument openDocument(UUID id, DocumentKind kind, UUID reviewerId) {
    return open.execute(id, kind, reviewerId);
  }

  @Override public void approve(UUID id, UUID reviewerId) { decide.approve(id, reviewerId); }

  @Override
  public void reject(UUID id, UUID reviewerId, RejectReason reason, String note) {
    decide.reject(id, reviewerId, reason, note);
  }

  @Override public void escalate(UUID id, UUID reviewerId, String note) { decide.escalate(id, reviewerId, note); }

  @Override public StudentStanding standing(UUID studentId) { return standing.of(studentId); }
}
