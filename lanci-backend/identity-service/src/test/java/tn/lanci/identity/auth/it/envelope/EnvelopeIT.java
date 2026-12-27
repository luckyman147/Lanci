package tn.lanci.identity.auth.it.envelope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;

/** Every JSON answer has the same shape: success, status, message, data or error, and meta (trace id, response time). */
class EnvelopeIT extends IntegrationTestBase {

  /** The other tests ask for the bare format; these ask for the envelope. */
  private static MockHttpServletRequestBuilder enveloped(MockHttpServletRequestBuilder request) {
    return request.header("X-Response-Format", "envelope");
  }

  private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(enveloped(request));
  }

  @Test
  void aSuccessCarriesStatusMessageDataAndTheResponseTime() throws Exception {
    send(get("/api/v1/lists/schools")).andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith("application/json"))
        .andExpect(jsonPath("$.success").value(true)).andExpect(jsonPath("$.status").value(200))
        .andExpect(jsonPath("$.message").value("OK"))
        .andExpect(jsonPath("$.data", hasItem("ISTICOM Sousse")))
        .andExpect(jsonPath("$.error").doesNotExist())
        .andExpect(jsonPath("$.meta.traceId").isNotEmpty())
        .andExpect(jsonPath("$.meta.durationMs", greaterThanOrEqualTo(0)))
        .andExpect(jsonPath("$.meta.timestamp").isNotEmpty())
        .andExpect(jsonPath("$.meta.path").value("/api/v1/lists/schools"))
        .andExpect(header().string("X-Response-Time", endsWith("ms")));
  }

  @Test
  void theTraceIdInTheBodyIsTheOneInTheHeader() throws Exception {
    var result = send(get("/api/v1/lists/fields").header("X-Request-Id", "trace-abc-12345")).andReturn();
    assertThat(result.getResponse().getHeader("X-Request-Id")).isEqualTo("trace-abc-12345");
    assertThat(mapper.readTree(result.getResponse().getContentAsString()).at("/meta/traceId").asText())
        .isEqualTo("trace-abc-12345");
  }

  @Test
  void aCreatedResourceSaysSo() throws Exception {
    String email = sessions.uniqueEmail();
    send(post("/api/v1/auth/register").contentType("application/json").content(mapper.writeValueAsString(Map.of(
        "firstName", "Sana", "lastName", "Amri", "email", email, "password", "correct-horse-battery-1",
        "role", "STUDENT", "locale", "fr", "termsVersion", "2026-12", "termsAccepted", true))))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.status").value(201)).andExpect(jsonPath("$.message").value("Created"))
        .andExpect(jsonPath("$.data.status").value("PENDING_EMAIL"));
  }

  @Test
  void aBusinessErrorCarriesTheCodeTheMessageAndItsDetails() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    send(post("/api/v1/auth/login").header("X-LANCI-App", "web").contentType("application/json")
        .content(mapper.writeValueAsString(Map.of("email", email, "password", "wrong-password-1"))))
        .andExpect(status().isUnauthorized()).andExpect(content().contentTypeCompatibleWith("application/json"))
        .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.message").isNotEmpty()).andExpect(jsonPath("$.data").doesNotExist())
        .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
        .andExpect(jsonPath("$.error.title").isNotEmpty())
        .andExpect(jsonPath("$.meta.traceId").isNotEmpty()).andExpect(jsonPath("$.meta.durationMs").isNumber())
        .andExpect(header().string("X-Response-Time", endsWith("ms")));
  }

  @Test
  void aValidationErrorListsTheFieldsAtFault() throws Exception {
    send(post("/api/v1/auth/register").contentType("application/json").content(mapper.writeValueAsString(Map.of(
        "firstName", "Sana", "lastName", "Amri", "email", "not-an-email", "password", "x", "role", "STUDENT",
        "locale", "fr", "termsVersion", "2026-12", "termsAccepted", true))))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.success").value(false))
        .andExpect(jsonPath("$.status").value(422)).andExpect(jsonPath("$.error.code").value("INVALID_EMAIL"))
        .andExpect(jsonPath("$.message").isNotEmpty());
  }

  @Test
  void anErrorOfTheSecurityFilterHasTheSameShape() throws Exception {
    send(get("/api/v1/admin/users")).andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.meta.traceId").isNotEmpty())
        .andExpect(header().string("X-Response-Time", endsWith("ms")));

    String student = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");
    send(get("/api/v1/admin/users").header("Authorization", "Bearer " + student)).andExpect(status().isForbidden())
        .andExpect(jsonPath("$.success").value(false)).andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
  }

  @Test
  void aStaffAnswerWithAListIsWrappedToo() throws Exception {
    StaffSession support = sessions.staff(Role.SUPPORT);
    send(get("/api/v1/admin/users?size=2").header("Authorization", "Bearer " + support.accessToken()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
        .andExpect(jsonPath("$.data.items").isArray()).andExpect(jsonPath("$.data.total").isNumber());
  }

  @Test
  void theKeysOtherServicesReadAndTheCallsBetweenServicesStayBare() throws Exception {
    send(get("/.well-known/jwks.json")).andExpect(status().isOk()).andExpect(jsonPath("$.keys").isArray())
        .andExpect(jsonPath("$.success").doesNotExist());
    send(get("/api/v1/internal/settings").header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk()).andExpect(jsonPath("$['ai.dailyLimit']").isNumber())
        .andExpect(jsonPath("$.success").doesNotExist());
    send(get("/api/v1/internal/settings")).andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.code").value("UNAUTHORIZED")).andExpect(jsonPath("$.success").doesNotExist());
  }

  @Test
  void aCallerWhoAsksForTheBareFormatGetsTheOldBodies() throws Exception {
    mvc.perform(get("/api/v1/lists/schools").header("X-Response-Format", "raw")).andExpect(status().isOk())
        .andExpect(jsonPath("$[0]").value("ISTICOM Sousse")).andExpect(jsonPath("$.success").doesNotExist());
    mvc.perform(get("/api/v1/admin/users").header("X-Response-Format", "raw")).andExpect(status().isUnauthorized())
        .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED")).andExpect(jsonPath("$.success").doesNotExist());
  }

  @Test
  void theDefaultIsTheEnvelope_soTheBareFormatMustBeAskedFor() throws Exception {
    // no header at all, as the web app sends it: the envelope. (MockMvc here adds the bare header by default,
    // so this request removes it by naming another value.)
    mvc.perform(get("/api/v1/lists/schools").header("X-Response-Format", "")).andExpect(status().isOk())
        .andExpect(jsonPath("$.success").value(true)).andExpect(content().string(not(containsString("problem"))));
  }
}
