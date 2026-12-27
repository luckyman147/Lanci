package tn.lanci.identity.verification.app.student.draft;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.VerificationModels.StatusView;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.CinVault;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentCrypto;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;
import tn.lanci.identity.verification.app.port.VerificationPorts.FileInspector;
import tn.lanci.identity.verification.app.port.VerificationPorts.InspectedFile;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrReader;
import tn.lanci.identity.verification.app.port.VerificationPorts.SealedFile;
import tn.lanci.identity.verification.app.student.view.StatusViews;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.details.CardCheck;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.document.FileType;
import tn.lanci.identity.verification.domain.document.StoredDocument;
import tn.lanci.identity.verification.domain.document.StoredDocument.OcrNote;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.status.CaseStatus;

/**
 * V-01, V-02: one file at a time. It is inspected, encrypted with its own key, and only then sent
 * to storage; replacing a file removes the old one.
 */
@Service
@Transactional
public class UploadDocument {

  private final CaseRepository cases;
  private final DocumentRepository documents;
  private final FileInspector inspector;
  private final OcrReader ocr;
  private final CinVault cinVault;
  private final DocumentCrypto crypto;
  private final DocumentStorage storage;
  private final AuditTrail audit;
  private final StatusViews views;
  private final Clock clock;

  @SuppressWarnings("java:S107")
  UploadDocument(CaseRepository cases, DocumentRepository documents, FileInspector inspector, OcrReader ocr,
      CinVault cinVault, DocumentCrypto crypto, DocumentStorage storage, AuditTrail audit, StatusViews views, Clock clock) {
    this.cases = cases;
    this.documents = documents;
    this.inspector = inspector;
    this.ocr = ocr;
    this.cinVault = cinVault;
    this.crypto = crypto;
    this.storage = storage;
    this.audit = audit;
    this.views = views;
    this.clock = clock;
  }

  public StatusView execute(UUID studentId, DocumentKind kind, String fileName, byte[] bytes) {
    VerificationCase c = cases.findByStudent(studentId).orElseThrow(() ->
        new VerificationException(VerificationError.WRONG_STATE, "Fill in your details first"));
    if (c.status() != CaseStatus.DRAFT) {
      throw new VerificationException(VerificationError.WRONG_STATE, "This case is already " + c.status());
    }
    if (c.consent() == null) {
      throw new VerificationException(VerificationError.CONSENT_REQUIRED, "Accept the privacy notice first");
    }
    InspectedFile inspected = inspector.inspect(bytes);
    FileType type = inspected.type();
    OcrNote ocrNote = cardCheck(c, kind, type, inspected.bytes());
    SealedFile sealed = crypto.encrypt(inspected.bytes());
    String key = c.id() + "/" + UUID.randomUUID();
    storage.put(key, sealed.bytes());
    Instant now = clock.instant();
    var previous = documents.find(c.id(), kind);
    try {
      documents.save(new StoredDocument(UUID.randomUUID(), c.id(), kind, cleanName(fileName, type),
          type.contentType(), inspected.bytes().length, key, sealed.wrappedKey(), now, ocrNote));
    } catch (RuntimeException e) {
      storage.delete(key);
      throw e;
    }
    previous.ifPresent(old -> storage.delete(old.storageKey()));
    Map<String, Object> detail = new java.util.LinkedHashMap<>(Map.of("kind", kind.name()));
    if (ocrNote != null) {
      detail.put("ocr", ocrNote.status());
      if (ocrNote.nameFound() != null) {
        detail.put("nameFound", ocrNote.nameFound());
      }
      if (ocrNote.cinFound() != null) {
        detail.put("cinFound", ocrNote.cinFound());
      }
    }
    audit.record(c.id(), studentId, "DOCUMENT_UPLOADED", detail, now);
    return views.student(c);
  }

  /**
   * Reads the front of the ID card and the student card (not the back) and checks that the picture is that card.
   * A picture with text but none of the words of such a card is refused; a card whose name or CIN was not found
   * is accepted with a note for the reviewer (OCR makes mistakes, and a person decides anyway); when nothing
   * could be read at all it is accepted as "not read". What was read is never kept: only the verdicts are.
   */
  private OcrNote cardCheck(VerificationCase c, DocumentKind kind, FileType type, byte[] bytes) {
    if (kind == DocumentKind.CIN_BACK || !type.isImage()) {
      return null;
    }
    var text = ocr.read(bytes);
    if (text.isEmpty()) {
      return OcrNote.notRead();
    }
    var details = c.details();
    String expectedCin = c.cin() == null ? null : c.cin().hash();
    var reading = CardCheck.read(kind, text.get().lines(), details == null ? null : details.fullName(),
        details == null ? null : details.school(),
        candidate -> expectedCin != null && expectedCin.equals(cinVault.hash(candidate)));
    if (!reading.looksLikeCard()) {
      throw new VerificationException(VerificationError.FILE_REJECTED, "The file was refused: NOT_A_CARD",
          List.of(new VerificationException.FieldIssue("file", "NOT_A_CARD")));
    }
    return OcrNote.read(reading.nameFound(), reading.cinFound());
  }

  /** Only for showing the name back to the student; it never takes part in the storage path. */
  static String cleanName(String raw, FileType type) {
    String base = raw == null ? "" : raw.replaceAll("[\\\\/]", "_").replaceAll("[\\p{Cntrl}]", "").trim();
    if (base.isEmpty()) {
      base = "document." + type.extension();
    }
    return base.length() > 100 ? base.substring(base.length() - 100) : base;
  }
}
