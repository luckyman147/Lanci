package tn.lanci.identity.auth.it.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import tn.lanci.identity.auth.it.support.TestClockConfig.MutableClock;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.PasswordHasher;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.role.RoleConflictPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;
import tn.lanci.identity.auth.infra.security.totp.TotpTestCodes;

/** Test helpers: create users, call the API, read tokens from the outbox, run the staff TOTP flow. */
@Component
public class Sessions {

  public static final String PASSWORD = "correct-horse-battery-1";

  /** A team member who finished enrolment. */
  public record StaffSession(String email, UUID userId, String accessToken, String totpSecret) {}

  private final MockMvc mvc;
  private final ObjectMapper mapper;
  private final JdbcTemplate jdbc;
  private final UserRepository users;
  private final PasswordHasher hasher;
  private final MutableClock clock;

  Sessions(MockMvc mvc, ObjectMapper mapper, JdbcTemplate jdbc, UserRepository users,
      PasswordHasher hasher, MutableClock clock) {
    this.mvc = mvc;
    this.mapper = mapper;
    this.jdbc = jdbc;
    this.users = users;
    this.hasher = hasher;
    this.clock = clock;
  }

  public String uniqueEmail() {
    return "u" + UUID.randomUUID().toString().substring(0, 8) + "@example.tn";
  }

  public ResultActions post(String path, String app, String bearer, Object body) throws Exception {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(path)
        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
    return mvc.perform(decorate(request, app, bearer));
  }

  public ResultActions get(String path, String bearer) throws Exception {
    return mvc.perform(decorate(MockMvcRequestBuilders.get(path), null, bearer));
  }

  private static MockHttpServletRequestBuilder decorate(MockHttpServletRequestBuilder b, String app, String bearer) {
    if (app != null) {
      b.header("X-LANCI-App", app);
    }
    return bearer == null ? b : b.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer);
  }

  public ResultActions postWithCookie(String path, String app, String cookie, Object body) throws Exception {
    MockHttpServletRequestBuilder request = MockMvcRequestBuilders.post(path)
        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body))
        .cookie(new jakarta.servlet.http.Cookie("lanci_rt", cookie));
    return mvc.perform(decorate(request, app, null));
  }

  /** The refresh cookie value set by a response (empty string when it was cleared), or null. */
  public String refreshCookie(ResultActions result) {
    String header = result.andReturn().getResponse().getHeader("Set-Cookie");
    return header == null ? null : header.substring("lanci_rt=".length(), header.indexOf(';'));
  }

  /** A team member signs in again with a fresh code (a code works once, so time moves on first). */
  public ResultActions staffLogin(StaffSession staff) throws Exception {
    clock.advance(java.time.Duration.ofSeconds(31));
    return login(staff.email(), PASSWORD, "backoffice", TotpTestCodes.code(staff.totpSecret(), clock.instant()));
  }

  public JsonNode json(ResultActions result) throws Exception {
    return mapper.readTree(result.andReturn().getResponse().getContentAsString());
  }

  public ResultActions register(String email, String password, String role) throws Exception {
    return post("/api/v1/auth/register", null, null, Map.of("firstName", "Yosri", "lastName", "Ben Salah",
        "email", email, "password", password, "role", role, "locale", "fr",
        "termsVersion", "2026-12", "termsAccepted", true));
  }

  public ResultActions login(String email, String password, String app, String otp) throws Exception {
    Map<String, Object> body = otp == null ? Map.of("email", email, "password", password)
        : Map.of("email", email, "password", password, "otp", otp);
    return post("/api/v1/auth/login", app, null, body);
  }

  /** The raw token the outbox holds for the newest email of this type (before it is sent). */
  public String outboxToken(String email, String type) {
    return jdbc.queryForObject("SELECT payload->'secrets'->>'token' FROM outbox_events WHERE type = ?"
        + " AND payload->'data'->>'email' = ? ORDER BY created_at DESC LIMIT 1", String.class, type, email);
  }

  /** A confirmed account created directly in the database; staff accounts still need TOTP. */
  public String createUser(Role role) {
    String email = uniqueEmail();
    var now = clock.instant();
    EmailAddress address = EmailAddress.of(email);
    User user = role.isSelfService()
        ? UserFactory.register(UUID.randomUUID(), address, "Test", role.name(), "fr", null, role,
            new TermsConsent("test", now), now)
        : UserFactory.inviteStaff(UUID.randomUUID(), address, "Test", role.name(), "fr", Set.of(role),
            RoleConflictPolicy.DEFAULT, now);
    user.changePassword(hasher.hash(PASSWORD));
    user.confirmEmail(now);
    users.save(user);
    return email;
  }

  public String accessToken(String email, String app) throws Exception {
    return json(login(email, PASSWORD, app, null)).get("accessToken").asText();
  }

  /** Creates a team member and walks the whole first sign-in (enrol, activate). */
  public StaffSession staff(Role role) throws Exception {
    String email = createUser(role);
    String enrolment = json(login(email, PASSWORD, "backoffice", null)).get("enrolmentToken").asText();
    String secret = json(post("/api/v1/auth/totp/setup", "backoffice", enrolment, Map.of())).get("secret").asText();
    String code = TotpTestCodes.code(secret, clock.instant());
    JsonNode session = json(post("/api/v1/auth/totp/activate", "backoffice", enrolment, Map.of("code", code)));
    UUID id = users.findByEmail(EmailAddress.of(email)).orElseThrow().id();
    return new StaffSession(email, id, session.get("accessToken").asText(), secret);
  }
}
