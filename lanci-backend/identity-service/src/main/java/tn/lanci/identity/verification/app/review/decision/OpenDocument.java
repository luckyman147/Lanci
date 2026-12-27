package tn.lanci.identity.verification.app.review.decision;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.OpenedDocument;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentCrypto;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/**
 * V-09: the only way a document leaves storage. Only the reviewer holding the case gets it, it is
 * decrypted here, and every opening is written to the access log.
 */
@Service
@Transactional
public class OpenDocument {

  private final CaseRepository cases;
  private final DocumentRepository documents;
  private final DocumentStorage storage;
  private final DocumentCrypto crypto;
  private final AuditTrail audit;
  private final Clock clock;

  @SuppressWarnings("java:S107")
  OpenDocument(CaseRepository cases, DocumentRepository documents, DocumentStorage storage,
      DocumentCrypto crypto, AuditTrail audit, Clock clock) {
    this.cases = cases;
    this.documents = documents;
    this.storage = storage;
    this.crypto = crypto;
    this.audit = audit;
    this.clock = clock;
  }

  public OpenedDocument execute(UUID caseId, DocumentKind kind, UUID reviewerId) {
    var now = clock.instant();
    var c = cases.findById(caseId).orElseThrow(() ->
        new VerificationException(VerificationError.NOT_FOUND, "Case not found"));
    c.requireClaimBy(reviewerId, now);
    var doc = documents.find(caseId, kind).orElseThrow(() ->
        new VerificationException(VerificationError.NOT_FOUND, "Document not found"));
    byte[] plain = crypto.decrypt(doc.wrappedKey(), storage.get(doc.storageKey()));
    audit.documentOpened(caseId, kind, reviewerId, now);
    return new OpenedDocument(doc.contentType(), doc.fileName(), plain);
  }
}
