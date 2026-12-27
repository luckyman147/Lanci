package tn.lanci.identity.verification.app;

import java.util.UUID;
import tn.lanci.identity.verification.app.VerificationModels.CaseView;
import tn.lanci.identity.verification.app.VerificationModels.DetailsCommand;
import tn.lanci.identity.verification.app.VerificationModels.OpenedDocument;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.VerificationModels.StudentStanding;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueTab;
import tn.lanci.identity.verification.app.review.queue.ReviewQueue;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.status.RejectReason;

/** The only door into the verification module (architecture v1.3: modules talk through facades). */
public interface VerificationFacade {

  // the student
  StatusView status(UUID studentId);

  StatusView saveDetails(UUID studentId, DetailsCommand details);

  StatusView acceptConsent(UUID studentId, String privacyVersion);

  StatusView upload(UUID studentId, DocumentKind kind, String fileName, byte[] bytes);

  StatusView submit(UUID studentId);

  StatusView restart(UUID studentId);

  // the reviewer
  ReviewQueue.Page queue(QueueTab tab, String search);

  CaseView caseDetail(UUID caseId, boolean fullCin);

  CaseView claim(UUID caseId, UUID reviewerId, boolean fullCin);

  OpenedDocument openDocument(UUID caseId, DocumentKind kind, UUID reviewerId);

  void approve(UUID caseId, UUID reviewerId);

  void reject(UUID caseId, UUID reviewerId, RejectReason reason, String note);

  void escalate(UUID caseId, UUID reviewerId, String note);

  // other services
  StudentStanding standing(UUID studentId);
}
