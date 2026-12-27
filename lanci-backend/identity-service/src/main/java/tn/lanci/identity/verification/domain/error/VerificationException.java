package tn.lanci.identity.verification.domain.error;

import java.util.List;
import java.util.Map;

public class VerificationException extends RuntimeException {

  /** One problem next to one field (or one document kind), with a stable code the web app translates. */
  public record FieldIssue(String field, String code) {}

  private final VerificationError error;
  private final transient List<FieldIssue> fields;
  private final transient Map<String, Object> details;

  public VerificationException(VerificationError error, String message) {
    this(error, message, List.of(), Map.of());
  }

  public VerificationException(VerificationError error, String message, List<FieldIssue> fields) {
    this(error, message, fields, Map.of());
  }

  public VerificationException(
      VerificationError error, String message, List<FieldIssue> fields, Map<String, Object> details) {
    super(message);
    this.error = error;
    this.fields = List.copyOf(fields);
    this.details = Map.copyOf(details);
  }

  public VerificationError error() { return error; }

  public List<FieldIssue> fields() { return fields; }

  public Map<String, Object> details() { return details; }
}
