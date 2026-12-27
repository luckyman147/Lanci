package tn.lanci.identity.verification.it.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.Sessions;
import tn.lanci.identity.verification.domain.details.DetailsRules;
import tn.lanci.identity.verification.support.TestImages;

/** Test helpers for the verification journey: students at every step, and the calls they make. */
@Component
public class Cases {

  public static final String KIND_CARD = "STUDENT_CARD";
  public static final String KIND_CIN_FRONT = "CIN_FRONT";
  public static final String KIND_CIN_BACK = "CIN_BACK";

  /** A confirmed student and what the form needs to match them. */
  public record Student(String email, UUID id, String token, String fullName) {}

  private final MockMvc mvc;
  private final ObjectMapper mapper;
  private final Sessions sessions;
  private final Clock clock;
  private final Random random = new Random();

  Cases(MockMvc mvc, ObjectMapper mapper, Sessions sessions, Clock clock) {
    this.mvc = mvc;
    this.mapper = mapper;
    this.sessions = sessions;
    this.clock = clock;
  }

  public Student student() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    String token = sessions.accessToken(email, "web");
    JsonNode me = sessions.json(sessions.get("/api/v1/auth/me", token));
    String name = me.get("profile").get("firstName").asText() + " " + me.get("profile").get("lastName").asText();
    return new Student(email, UUID.fromString(me.get("id").asText()), token, name);
  }

  /** The same student with a new token, after the clock moved on. */
  public Student signedInAgain(Student s) throws Exception {
    return new Student(s.email(), s.id(), sessions.accessToken(s.email(), "web"), s.fullName());
  }

  public Map<String, Object> validDetails(Student s) {
    var today = DetailsRules.today(clock.instant());
    Map<String, Object> body = new HashMap<>();
    body.put("fullName", s.fullName());
    body.put("cin", String.format("%08d", random.nextInt(100_000_000)));
    body.put("birthDate", "2005-03-14");
    body.put("phone", "+216 20 123 456");
    body.put("school", "ISTICOM Sousse");
    body.put("fieldOfStudy", "Computer science");
    body.put("studentNumber", "2026-IT-0457");
    body.put("academicYear", DetailsRules.currentAcademicYear(today));
    body.put("cardExpiry", today.plusDays(300).toString());
    return body;
  }

  public ResultActions saveDetails(Student s, Map<String, Object> body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.put("/api/v1/verification/me/details")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + s.token()).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body)));
  }

  public ResultActions consent(Student s, String version) throws Exception {
    return sessions.post("/api/v1/verification/me/consent", null, s.token(), Map.of("version", version));
  }

  public ResultActions upload(Student s, String kind, byte[] bytes) throws Exception {
    var file = new MockMultipartFile("file", "scan.jpg", "image/jpeg", bytes);
    return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/verification/me/documents").file(file)
        .param("kind", kind).header(HttpHeaders.AUTHORIZATION, "Bearer " + s.token()));
  }

  public ResultActions submit(Student s) throws Exception {
    return sessions.post("/api/v1/verification/me/submit", null, s.token(), Map.of());
  }

  public ResultActions restart(Student s) throws Exception {
    return sessions.post("/api/v1/verification/me/restart", null, s.token(), Map.of());
  }

  public ResultActions status(Student s) throws Exception {
    return sessions.get("/api/v1/verification/me", s.token());
  }

  /** Details, consent and the three files are in; not yet submitted. */
  public Student readyToSubmit() throws Exception {
    Student s = student();
    saveDetails(s, validDetails(s));
    consent(s, "1.0");
    upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 11));
    upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 12));
    upload(s, KIND_CIN_BACK, TestImages.sharpJpeg(900, 700, 13));
    return s;
  }

  public Student submitted() throws Exception {
    Student s = readyToSubmit();
    submit(s);
    return s;
  }
}
