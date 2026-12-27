package tn.lanci.platform.error;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.Map;

/** application/problem+json body (architecture v1.3, section 7.1). */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiProblem(
    String type,
    String title,
    int status,
    String detail,
    String code,
    String traceId,
    List<FieldProblem> errors,
    @JsonAnyGetter Map<String, Object> extras) {

  public static final String TYPE_BASE = "https://lanci.tn/problems/";

  public record FieldProblem(String field, String code, String message) {}
}
