package tn.lanci.platform.response;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import tn.lanci.platform.error.ApiProblem;
import tn.lanci.platform.trace.RequestInfo;
import tn.lanci.platform.trace.TraceIdFilter;

/**
 * The shape of every JSON answer of the API:
 *
 * <pre>
 * { "success": true,  "status": 200, "message": "OK", "data": {...}, "meta": { traceId, timestamp, durationMs, path } }
 * { "success": false, "status": 409, "message": "...", "error": { code, title, detail, errors[], ... }, "meta": {...} }
 * </pre>
 *
 * {@code data} is exactly what the endpoint returned before the envelope existed.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiEnvelope(boolean success, int status, String message, Object data, ErrorBody error, Meta meta) {

  /** Where and when the answer was made: the trace id (same as the X-Request-Id header) and the response time. */
  public record Meta(String traceId, String timestamp, long durationMs, String path) {}

  /** What went wrong. {@code code} is the stable value clients switch on; {@code errors} lists the fields at fault. */
  @JsonInclude(JsonInclude.Include.NON_EMPTY)
  public record ErrorBody(
      String code,
      String type,
      String title,
      String detail,
      List<ApiProblem.FieldProblem> errors,
      @JsonAnyGetter Map<String, Object> extras) {}

  public static ApiEnvelope ok(int status, Object data) {
    return new ApiEnvelope(true, status, reason(status), data, null, metaNow());
  }

  public static ApiEnvelope failure(ApiProblem p) {
    String message = p.detail() != null && !p.detail().isBlank() ? p.detail() : p.title();
    return new ApiEnvelope(false, p.status(), message, null,
        new ErrorBody(p.code(), p.type(), p.title(), p.detail(), p.errors(), p.extras()), metaNow());
  }

  private static Meta metaNow() {
    return new Meta(TraceIdFilter.current(), Instant.now().toString(), RequestInfo.durationMs(), RequestInfo.path());
  }

  private static String reason(int status) {
    HttpStatus known = HttpStatus.resolve(status);
    return known == null ? "OK" : known.getReasonPhrase();
  }
}
