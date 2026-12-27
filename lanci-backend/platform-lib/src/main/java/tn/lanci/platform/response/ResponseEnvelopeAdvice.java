package tn.lanci.platform.response;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import tn.lanci.platform.error.ApiProblem;
import tn.lanci.platform.trace.RequestInfo;

/**
 * Puts every JSON answer of our controllers in the {@link ApiEnvelope}: the data of a success, or the problem of an
 * error. Left alone: files and images (not JSON), actuator and API documentation (not our controllers), endpoints
 * marked {@link NoEnvelope}, calls between services (/api/v1/internal/), and callers that send
 * {@code X-Response-Format: raw}, who get the bodies the API had before (errors as problem+json).
 */
@ControllerAdvice
public class ResponseEnvelopeAdvice implements ResponseBodyAdvice<Object> {

  private static final MediaType PROBLEM = MediaType.parseMediaType("application/problem+json");

  @Override
  public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
    Class<?> owner = returnType.getContainingClass();
    return MappingJackson2HttpMessageConverter.class.isAssignableFrom(converterType)
        && owner.getName().startsWith("tn.lanci.")
        && !owner.isAnnotationPresent(NoEnvelope.class)
        && !returnType.hasMethodAnnotation(NoEnvelope.class);
  }

  @Override
  public Object beforeBodyWrite(
      Object body,
      MethodParameter returnType,
      MediaType selectedContentType,
      Class<? extends HttpMessageConverter<?>> selectedConverterType,
      ServerHttpRequest request,
      ServerHttpResponse response) {
    HttpHeaders headers = response.getHeaders();
    if (body instanceof ApiEnvelope || RequestInfo.internal()) {
      return body;
    }
    if (RequestInfo.raw()) {
      if (body instanceof ApiProblem) {
        headers.setContentType(PROBLEM);
      }
      return body;
    }
    headers.set("X-Response-Time", RequestInfo.durationMs() + "ms");
    if (body instanceof ApiProblem problem) {
      headers.setContentType(MediaType.APPLICATION_JSON);
      return ApiEnvelope.failure(problem);
    }
    int status = response instanceof ServletServerHttpResponse servlet ? servlet.getServletResponse().getStatus() : 200;
    return status >= 400 ? body : ApiEnvelope.ok(status, body);
  }
}
