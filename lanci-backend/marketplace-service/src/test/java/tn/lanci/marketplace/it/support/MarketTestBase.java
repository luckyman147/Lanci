package tn.lanci.marketplace.it.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.PostgreSQLContainer;
import tn.lanci.marketplace.MarketplaceServiceApplication;
import tn.lanci.marketplace.app.port.MarketPorts.Standing;
import tn.lanci.marketplace.it.support.TestSecurity.FakeStudents;

/** One real PostgreSQL for every integration test; each test makes its own users, so tests do not collide. */
@SpringBootTest(classes = MarketplaceServiceApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test-keys")
@Import({TestSecurity.class, BareResponses.class})
public abstract class MarketTestBase {

  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

  static {
    POSTGRES.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
  }

  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper mapper;
  @Autowired protected FakeStudents students;

  /** A person with a token: a business or a student. */
  public record Person(UUID id, String token) {}

  protected Person business() {
    UUID id = UUID.randomUUID();
    return new Person(id, TestSecurity.token(id, "BUSINESS", TestSecurity.BUSINESS));
  }

  protected Person student() {
    UUID id = UUID.randomUUID();
    return new Person(id, TestSecurity.token(id, "STUDENT", TestSecurity.STUDENT));
  }

  protected Person verifiedStudent() {
    Person p = student();
    students.standings.put(p.id(), new Standing(true, "Yosri Ben Salah", "ISTICOM Sousse", "Computer science"));
    return p;
  }

  protected ResultActions call(String method, String path, Person who, Object body) throws Exception {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(
        org.springframework.http.HttpMethod.valueOf(method), path).contentType(MediaType.APPLICATION_JSON);
    if (body != null) {
      request.content(mapper.writeValueAsString(body));
    }
    if (who != null) {
      request.header(HttpHeaders.AUTHORIZATION, "Bearer " + who.token());
    }
    return mvc.perform(request);
  }

  protected JsonNode json(ResultActions result) throws Exception {
    return mapper.readTree(result.andReturn().getResponse().getContentAsString());
  }

  protected Map<String, Object> company() {
    return Map.of("name", "Café El Medina", "sector", "Food and drink", "city", "Tunis",
        "description", "A neighbourhood café that wants a brand it can be proud of.");
  }

  protected Map<String, Object> opportunity(String title, String type, String city, int deadlineInDays) {
    Map<String, Object> body = new HashMap<>();
    body.put("title", title);
    body.put("description", "We need help with " + title.toLowerCase() + " for our small business.");
    body.put("type", type);
    body.put("mode", "REMOTE");
    body.put("city", city);
    body.put("budgetMin", 300);
    body.put("budgetMax", 500);
    body.put("deadline", LocalDate.now().plusDays(deadlineInDays).toString());
    return body;
  }

  /** A business with a company page and one active opportunity. */
  protected record Posted(Person owner, String opportunityId) {}

  protected Posted postedBy(String title, String type, String city) throws Exception {
    Person owner = business();
    call("PUT", "/api/v1/company/me", owner, company()).andReturn();
    String id = json(call("POST", "/api/v1/business/opportunities", owner, opportunity(title, type, city, 20)))
        .get("id").asText();
    return new Posted(owner, id);
  }

  protected List<String> titles(JsonNode page) {
    return page.get("items").findValuesAsText("title");
  }
}
