package tn.lanci.marketplace.it.envelope;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** Every JSON answer has the same shape: success, status, message, data or error, and meta (trace id, response time). */
class EnvelopeIT extends MarketTestBase {

  /** The other tests ask for the bare format; these name another value, so they get the envelope. */
  private ResultActions send(MockHttpServletRequestBuilder request, Person who) throws Exception {
    request.header("X-Response-Format", "envelope");
    if (who != null) {
      request.header(HttpHeaders.AUTHORIZATION, "Bearer " + who.token());
    }
    return mvc.perform(request);
  }

  @Test
  void thePublicListIsWrappedWithItsStatusMessageAndResponseTime() throws Exception {
    postedBy("Envelope list", "LOGO", "Tunis");

    send(get("/api/v1/opportunities?size=3"), null).andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("application/json"))
        .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.status").value(200))
        .andExpect(jsonPath("$.message").value("OK")).andExpect(jsonPath("$.data.items").isArray())
        .andExpect(jsonPath("$.data.total").isNumber()).andExpect(jsonPath("$.error").doesNotExist())
        .andExpect(jsonPath("$.meta.traceId").isNotEmpty())
        .andExpect(jsonPath("$.meta.durationMs", greaterThanOrEqualTo(0)))
        .andExpect(jsonPath("$.meta.path").value("/api/v1/opportunities"))
        .andExpect(header().string("X-Response-Time", endsWith("ms")))
        .andExpect(header().exists("ETag"));
  }

  @Test
  void aCreatedResourceSaysCreated() throws Exception {
    Person owner = business();
    // the company page comes first
    send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/company/me")
        .contentType("application/json").content(mapper.writeValueAsString(company())), owner).andExpect(status().isOk())
        .andExpect(jsonPath("$.data.name").isNotEmpty());
    send(post("/api/v1/business/opportunities").contentType("application/json")
        .content(mapper.writeValueAsString(opportunity("Envelope create", "LOGO", "Tunis", 20))), owner)
        .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value(201))
        .andExpect(jsonPath("$.message").value("Created")).andExpect(jsonPath("$.data.id").isNotEmpty());
  }

  @Test
  void anErrorCarriesTheCodeTheMessageAndTheTraceId() throws Exception {
    Person owner = business();
    send(get("/api/v1/business/opportunities/" + UUID.randomUUID()), owner).andExpect(status().is4xxClientError())
        .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.status").isNumber())
        .andExpect(jsonPath("$.message").isNotEmpty()).andExpect(jsonPath("$.data").doesNotExist())
        .andExpect(jsonPath("$.error.code").isNotEmpty()).andExpect(jsonPath("$.meta.traceId").isNotEmpty())
        .andExpect(header().string("X-Response-Time", endsWith("ms")));
  }

  @Test
  void aValidationErrorListsTheFieldsAtFault() throws Exception {
    Person owner = business();
    send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/company/me")
        .contentType("application/json").content(mapper.writeValueAsString(Map.of("name", ""))), owner)
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.status").value(422)).andExpect(jsonPath("$.error.errors").isNotEmpty());
  }

  @Test
  void aMissingTokenAndAMissingPermissionHaveTheSameShape() throws Exception {
    send(get("/api/v1/applications/mine"), null).andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.meta.traceId").isNotEmpty());
    send(get("/api/v1/applications/mine"), business()).andExpect(status().isForbidden())
        .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
  }

  @Test
  void aCallerWhoAsksForTheBareFormatGetsTheOldBodies() throws Exception {
    mvc.perform(get("/api/v1/opportunities?size=3").header("X-Response-Format", "raw")).andExpect(status().isOk())
        .andExpect(jsonPath("$.items").isArray()).andExpect(jsonPath("$.success").doesNotExist());
    mvc.perform(get("/api/v1/applications/mine").header("X-Response-Format", "raw")).andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
  }
}
