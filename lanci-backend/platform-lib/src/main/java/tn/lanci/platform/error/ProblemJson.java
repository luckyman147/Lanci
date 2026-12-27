package tn.lanci.platform.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import tn.lanci.platform.response.ApiEnvelope;
import tn.lanci.platform.trace.RequestInfo;
import tn.lanci.platform.trace.TraceIdFilter;

/** Builds and writes problem+json outside the MVC layer (security filters). */
public final class ProblemJson {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private ProblemJson() {}

  public static ApiProblem of(
      int status,
      String code,
      String title,
      String detail,
      List<ApiProblem.FieldProblem> errors,
      Map<String, Object> extras) {
    return new ApiProblem(
        ApiProblem.TYPE_BASE + code.toLowerCase().replace('_', '-'),
        title,
        status,
        detail,
        code,
        TraceIdFilter.current(),
        errors == null ? List.of() : errors,
        extras == null ? Map.of() : extras);
  }

  /**
   * Writes an error the security filters produced, in the same format MVC errors get: the envelope, or problem+json
   * for a caller that asked for the bare format (and for calls between services).
   */
  public static void write(HttpServletResponse response, ApiProblem problem) throws IOException {
    response.setStatus(problem.status());
    response.setCharacterEncoding("UTF-8");
    if (RequestInfo.raw() || RequestInfo.internal()) {
      response.setContentType("application/problem+json");
      MAPPER.writeValue(response.getOutputStream(), problem);
      return;
    }
    response.setContentType("application/json");
    response.setHeader("X-Response-Time", RequestInfo.durationMs() + "ms");
    MAPPER.writeValue(response.getOutputStream(), ApiEnvelope.failure(problem));
  }
}
