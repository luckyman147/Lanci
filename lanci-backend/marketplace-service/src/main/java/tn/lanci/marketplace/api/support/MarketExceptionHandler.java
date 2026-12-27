package tn.lanci.marketplace.api.support;

import java.util.List;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.platform.error.ApiProblem;
import tn.lanci.platform.error.ApiProblem.FieldProblem;
import tn.lanci.platform.error.ProblemJson;

/** Marketplace errors as problem+json; field problems carry a code the web app translates. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class MarketExceptionHandler {

  private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

  @ExceptionHandler(MarketException.class)
  public ResponseEntity<ApiProblem> handle(MarketException ex) {
    List<FieldProblem> fields = ex.fields().stream()
        .map(f -> new FieldProblem(f.field(), f.code(), f.code())).toList();
    int status = status(ex.error());
    ApiProblem problem = ProblemJson.of(status, ex.error().name(), title(ex.error()), ex.getMessage(), fields, Map.of());
    return ResponseEntity.status(status).contentType(PROBLEM).body(problem);
  }

  /** A file over the upload limit, or no file at all: the same field problem the image rules give. */
  @ExceptionHandler({MaxUploadSizeExceededException.class, MissingServletRequestPartException.class})
  public ResponseEntity<ApiProblem> upload(Exception ex) {
    String code = ex instanceof MaxUploadSizeExceededException ? "FILE_TOO_LARGE" : "FILE_REQUIRED";
    return handle(new MarketException(MarketError.VALIDATION_FAILED, "Image refused",
        List.of(new MarketException.FieldIssue("file", code))));
  }

  static int status(MarketError error) {
    return switch (error) {
      case VALIDATION_FAILED -> 422;
      case COMPANY_REQUIRED, WRONG_STATE, ALREADY_APPLIED, OPPORTUNITY_CLOSED -> 409;
      case NOT_FOUND -> 404;
      case STUDENT_NOT_VERIFIED, COMPANY_NOT_VERIFIED -> 403;
      case IDENTITY_UNAVAILABLE -> 503;
      case TOO_MANY_MESSAGES -> 429;
    };
  }

  private static String title(MarketError error) {
    return error.name().charAt(0) + error.name().substring(1).toLowerCase().replace('_', ' ');
  }
}
