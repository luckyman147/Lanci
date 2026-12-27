package tn.lanci.platform.error;

import java.util.List;
import java.util.Map;

/** Thrown anywhere in a service to produce a problem+json response. */
public class ApiProblemException extends RuntimeException {

  private final int status;
  private final String code;
  private final String title;
  private final List<ApiProblem.FieldProblem> errors;
  private final Map<String, Object> extras;

  public ApiProblemException(
      int status,
      String code,
      String title,
      String detail,
      List<ApiProblem.FieldProblem> errors,
      Map<String, Object> extras) {
    super(detail == null ? title : detail);
    this.status = status;
    this.code = code;
    this.title = title;
    this.errors = errors == null ? List.of() : List.copyOf(errors);
    this.extras = extras == null ? Map.of() : Map.copyOf(extras);
  }

  public ApiProblemException(int status, String code, String title, String detail) {
    this(status, code, title, detail, List.of(), Map.of());
  }

  public int status() {
    return status;
  }

  public String code() {
    return code;
  }

  public String title() {
    return title;
  }

  public List<ApiProblem.FieldProblem> errors() {
    return errors;
  }

  public Map<String, Object> extras() {
    return extras;
  }
}
