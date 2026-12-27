package tn.lanci.platform.error.web;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tn.lanci.platform.error.ApiProblem;
import tn.lanci.platform.error.ApiProblemException;
import tn.lanci.platform.error.ProblemJson;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class ProblemDetailsAdvice {

  private static final Logger LOG = LoggerFactory.getLogger(ProblemDetailsAdvice.class);
  private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

  @ExceptionHandler(ApiProblemException.class)
  public ResponseEntity<ApiProblem> handle(ApiProblemException ex) {
    return respond(
        ProblemJson.of(ex.status(), ex.code(), ex.title(), ex.getMessage(), ex.errors(), ex.extras()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiProblem> handle(MethodArgumentNotValidException ex) {
    List<ApiProblem.FieldProblem> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(
                f ->
                    new ApiProblem.FieldProblem(
                        f.getField(),
                        f.getDefaultMessage() == null ? "INVALID" : f.getDefaultMessage(),
                        "Invalid value"))
            .toList();
    return respond(
        ProblemJson.of(
            422, "VALIDATION_FAILED", "Some fields are invalid", null, errors, Map.of()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiProblem> handle(HttpMessageNotReadableException ex) {
    return respond(ProblemJson.of(400, "BAD_REQUEST", "Malformed request body", null, null, null));
  }

  /** A path or query value of the wrong kind (an unknown enum name, text where a number is expected). */
  @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
  public ResponseEntity<ApiProblem> badParameter(Exception ex) {
    return respond(ProblemJson.of(400, "BAD_REQUEST", "A parameter is missing or has the wrong value", null, null, null));
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiProblem> handle(AccessDeniedException ex) {
    return respond(
        ProblemJson.of(403, "FORBIDDEN", "You are not allowed to do this", null, null, null));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiProblem> handle(NoResourceFoundException ex) {
    return respond(ProblemJson.of(404, "NOT_FOUND", "Not found", null, null, null));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiProblem> handleUnexpected(Exception ex) {
    LOG.error("Unexpected error", ex);
    return respond(ProblemJson.of(500, "INTERNAL_ERROR", "Something went wrong", null, null, null));
  }

  private static ResponseEntity<ApiProblem> respond(ApiProblem p) {
    return ResponseEntity.status(HttpStatus.valueOf(p.status())).contentType(PROBLEM).body(p);
  }
}
