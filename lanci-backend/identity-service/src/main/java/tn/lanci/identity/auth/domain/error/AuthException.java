package tn.lanci.identity.auth.domain.error;

import java.util.List;
import java.util.Map;

public class AuthException extends RuntimeException {

  private final AuthError error;
  private final Map<String, Object> details;
  private final List<FieldIssue> fields;

  public record FieldIssue(String field, String code) {}

  public AuthException(AuthError error, String message) {
    this(error, message, Map.of(), List.of());
  }

  public AuthException(AuthError error, String message, Map<String, Object> details) {
    this(error, message, details, List.of());
  }

  public AuthException(
      AuthError error, String message, Map<String, Object> details, List<FieldIssue> fields) {
    super(message);
    this.error = error;
    this.details = details == null ? Map.of() : Map.copyOf(details);
    this.fields = fields == null ? List.of() : List.copyOf(fields);
  }

  public AuthError error() {
    return error;
  }

  public Map<String, Object> details() {
    return details;
  }

  public List<FieldIssue> fields() {
    return fields;
  }
}
