package tn.lanci.identity.verification.api.support;

import java.util.List;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.platform.error.ApiProblem;
import tn.lanci.platform.error.ApiProblem.FieldProblem;
import tn.lanci.platform.error.ProblemJson;

/** Verification errors as problem+json; each field problem carries a code the web app translates. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 11)
public class VerificationExceptionHandler {

  private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

  @ExceptionHandler(VerificationException.class)
  public ResponseEntity<ApiProblem> handle(VerificationException ex) {
    List<FieldProblem> fields = ex.fields().stream()
        .map(f -> new FieldProblem(f.field(), f.code(), f.code())).toList();
    return respond(status(ex.error()), ex.error().name(), ex.getMessage(), fields, ex.details());
  }

  /** The server refuses oversized bodies before the use case runs; the answer is the same as for a big file. */
  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiProblem> tooLarge(MaxUploadSizeExceededException ex) {
    return respond(422, VerificationError.FILE_REJECTED.name(), "The file is too large",
        List.of(new FieldProblem("file", "FILE_TOO_LARGE", "FILE_TOO_LARGE")), Map.of());
  }

  private static ResponseEntity<ApiProblem> respond(int status, String code, String detail,
      List<FieldProblem> fields, Map<String, Object> details) {
    ApiProblem problem = ProblemJson.of(status, code, title(code), detail, fields, details);
    return ResponseEntity.status(status).contentType(PROBLEM).body(problem);
  }

  static int status(VerificationError error) {
    return switch (error) {
      case VALIDATION_FAILED, CONSENT_REQUIRED, FILE_REJECTED -> 422;
      case WRONG_STATE, CASE_CLAIMED, CLAIM_REQUIRED -> 409;
      case NOT_FOUND -> 404;
      case STORAGE_UNAVAILABLE -> 503;
    };
  }

  private static String title(String code) {
    return code.charAt(0) + code.substring(1).toLowerCase().replace('_', ' ');
  }
}
