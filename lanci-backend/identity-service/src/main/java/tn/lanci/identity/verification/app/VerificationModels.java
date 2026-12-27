package tn.lanci.identity.verification.app;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tn.lanci.identity.verification.domain.document.DocumentKind;

/** Commands and read models of the verification module. */
public final class VerificationModels {

  private VerificationModels() {}

  public record DetailsCommand(String fullName, String cin, LocalDate birthDate, String phone,
      String school, String fieldOfStudy, String studentNumber, String academicYear,
      LocalDate cardExpiry) {}

  public record DetailsView(String fullName, String cin, LocalDate birthDate, String phone,
      String school, String fieldOfStudy, String studentNumber, String academicYear,
      LocalDate cardExpiry) {}

  public record DocumentView(DocumentKind kind, String fileName, String contentType, long sizeBytes,
      Instant uploadedAt, OcrView ocr) {}

  /** What reading the card photo found: shown to the student (retake?) and to the reviewer (look closer?). */
  public record OcrView(String status, Boolean nameFound, Boolean cinFound) {}

  public record ConsentView(String version, Instant acceptedAt) {}

  public record DecisionView(String reasonCode, String note, Instant decidedAt) {}

  /** What the student sees on every verification screen (W04, W05, W06). */
  public record StatusView(String status, int attempt, int attemptsBeforeSeniorReview,
      String currentPrivacyVersion, DetailsView details, List<DocumentView> documents,
      ConsentView consent, Instant submittedAt, DecisionView decision, LocalDate validUntil) {}

  public record CheckView(String code, boolean passed) {}

  public record ClaimView(UUID reviewerId, String reviewerName, Instant until) {}

  /** The case a reviewer works on (O04). The CIN is masked unless the reviewer may open documents. */
  public record CaseView(UUID id, String status, int attempt, boolean escalated, Instant submittedAt,
      DetailsView details, List<DocumentView> documents, List<CheckView> checks, ClaimView claim) {}

  public record OpenedDocument(String contentType, String fileName, byte[] bytes) {}

  /** What other services ask: is this student verified now? */
  public record StudentStanding(UUID studentId, boolean verified, String status, String fullName, String school,
      String fieldOfStudy, LocalDate validUntil) {}
}
