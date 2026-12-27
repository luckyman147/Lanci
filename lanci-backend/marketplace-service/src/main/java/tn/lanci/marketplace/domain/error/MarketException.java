package tn.lanci.marketplace.domain.error;

import java.util.List;

public class MarketException extends RuntimeException {

  /** One problem next to one field, with a stable code the web app translates. */
  public record FieldIssue(String field, String code) {}

  private final MarketError error;
  private final transient List<FieldIssue> fields;

  public MarketException(MarketError error, String message) {
    this(error, message, List.of());
  }

  public MarketException(MarketError error, String message, List<FieldIssue> fields) {
    super(message);
    this.error = error;
    this.fields = List.copyOf(fields);
  }

  public MarketError error() { return error; }

  public List<FieldIssue> fields() { return fields; }
}
