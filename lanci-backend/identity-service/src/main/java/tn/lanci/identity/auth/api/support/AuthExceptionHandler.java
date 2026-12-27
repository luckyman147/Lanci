package tn.lanci.identity.auth.api.support;

import java.util.List;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.platform.error.ApiProblem;
import tn.lanci.platform.error.ApiProblem.FieldProblem;
import tn.lanci.platform.error.ProblemJson;

/** Turns the auth module's errors into problem+json with the right HTTP status. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class AuthExceptionHandler {

  private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

  @ExceptionHandler(AuthException.class)
  public ResponseEntity<ApiProblem> handle(AuthException ex) {
    List<FieldProblem> fields = ex.fields().stream()
        .map(f -> new FieldProblem(f.field(), f.code(), ex.getMessage())).toList();
    ApiProblem problem = ProblemJson.of(status(ex.error()), ex.error().name(), title(ex.error()),
        ex.getMessage(), fields, Map.copyOf(ex.details()));
    ResponseEntity.BodyBuilder response = ResponseEntity.status(problem.status()).contentType(PROBLEM);
    if (ex.details().get("retryAfterSeconds") instanceof Long seconds) {
      response.header("Retry-After", String.valueOf(seconds));
    }
    return response.body(problem);
  }

  static int status(AuthError error) {
    return switch (error) {
      case VALIDATION_FAILED, INVALID_EMAIL, WEAK_PASSWORD, TERMS_NOT_ACCEPTED, ROLE_NOT_ALLOWED -> 422;
      case EMAIL_ALREADY_USED, ROLE_CONFLICT, LAST_SUPER_ADMIN -> 409;
      case INVALID_CREDENTIALS, MFA_REQUIRED, INVALID_OTP, SESSION_INVALID -> 401;
      case ACCOUNT_LOCKED -> 423;
      case ACCOUNT_SUSPENDED, EMAIL_NOT_CONFIRMED, USE_BACK_OFFICE, FORBIDDEN, REAUTH_REQUIRED,
          ESCALATION_DENIED, SEALED_PERMISSION -> 403;
      case TOKEN_INVALID -> 400;
      case TOKEN_EXPIRED -> 410;
      case MFA_ENROLMENT_REQUIRED -> 428;
      case NOT_FOUND -> 404;
      case RATE_LIMITED -> 429;
    };
  }

  private static String title(AuthError error) {
    return error.name().charAt(0) + error.name().substring(1).toLowerCase().replace('_', ' ');
  }
}
