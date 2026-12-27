package tn.lanci.identity.verification.domain.document;

import java.time.Instant;
import java.util.UUID;

/**
 * Where an uploaded file lives. The bytes are already encrypted when they reach storage; the key
 * that opens them is stored here, itself wrapped with the verification master key.
 */
public record StoredDocument(
    UUID id,
    UUID caseId,
    DocumentKind kind,
    String fileName,
    String contentType,
    long sizeBytes,
    String storageKey,
    String wrappedKey,
    Instant uploadedAt,
    OcrNote ocr) {

  /**
   * The verdicts of reading the card photo (null on the record when the file is not read at all). {@code
   * nameFound} and {@code cinFound} are null when nothing was read or the check does not apply.
   */
  public record OcrNote(String status, Boolean nameFound, Boolean cinFound) {
    public static OcrNote notRead() {
      return new OcrNote("NOT_READ", null, null);
    }

    public static OcrNote read(boolean nameFound, Boolean cinFound) {
      return new OcrNote("READ", nameFound, cinFound);
    }
  }
}
