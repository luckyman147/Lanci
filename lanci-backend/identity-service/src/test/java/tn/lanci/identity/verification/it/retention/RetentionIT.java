package tn.lanci.identity.verification.it.retention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.verification.it.support.VerificationTestBase;
import tn.lanci.identity.verification.app.retention.ExpireCards;
import tn.lanci.identity.verification.app.retention.PurgeDocuments;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.it.support.Cases.Student;

/** V-09 and the card expiry: 30 days after a decision the documents are gone; an expired card ends it. */
class RetentionIT extends VerificationTestBase {

  @Autowired Cases cases;
  @Autowired PurgeDocuments purge;
  @Autowired ExpireCards expire;

  private Instant start;

  @BeforeEach
  void remember() {
    start = clock.instant();
  }

  /** The clock is shared by every test of the run, so each test puts it back. */
  @AfterEach
  void restore() {
    clock.set(start);
  }

  private Student approvedStudent() throws Exception {
    Student student = cases.submitted();
    UUID id = jdbc.queryForObject("SELECT id FROM verification_cases WHERE student_id = ?", UUID.class, student.id());
    var reviewer = sessions.staff(Role.REVIEWER);
    String base = "/api/v1/admin/verification/cases/" + id;
    sessions.post(base + "/claim", "backoffice", reviewer.accessToken(), Map.of());
    sessions.post(base + "/approve", "backoffice", reviewer.accessToken(), Map.of()).andExpect(status().isNoContent());
    return student;
  }

  private List<String> storageKeys(Student s) {
    return jdbc.queryForList("SELECT d.storage_key FROM verification_documents d JOIN verification_cases c"
        + " ON c.id = d.case_id WHERE c.student_id = ?", String.class, s.id());
  }

  @Test
  void documentsAreDeletedThirtyDaysAfterTheDecisionAndOnlyThen() throws Exception {
    Student student = approvedStudent();
    List<String> keys = storageKeys(student);
    assertThat(keys).hasSize(3);

    clock.advance(Duration.ofDays(29));
    purge.execute();
    assertThat(storageKeys(student)).hasSize(3);

    clock.advance(Duration.ofDays(2));
    assertThat(purge.execute()).isGreaterThanOrEqualTo(1);

    assertThat(storageKeys(student)).isEmpty();
    keys.forEach(key -> assertThat(Files.exists(STORAGE.resolve(key + ".bin"))).isFalse());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM review_events e JOIN verification_cases c ON c.id = e.case_id"
        + " WHERE c.student_id = ? AND e.action = 'DOCUMENTS_PURGED'", Integer.class, student.id())).isEqualTo(1);
    // only the result is kept
    assertThat(jdbc.queryForObject("SELECT status FROM verification_cases WHERE student_id = ?", String.class,
        student.id())).isEqualTo("APPROVED");
  }

  @Test
  void aPendingCaseKeepsItsDocumentsHoweverOldItIs() throws Exception {
    Student student = cases.submitted();
    clock.advance(Duration.ofDays(90));
    purge.execute();
    assertThat(storageKeys(student)).hasSize(3);
  }

  @Test
  void anApprovedStudentIsNoLongerVerifiedOnceTheCardRunsOut() throws Exception {
    Student student = approvedStudent();
    assertThat(standing(student)).contains("\"verified\":true");

    clock.advance(Duration.ofDays(299));
    assertThat(standing(student)).contains("\"verified\":true");
    clock.advance(Duration.ofDays(2));
    // other services see it at once, before the nightly job has run
    assertThat(standing(student)).contains("\"verified\":false").contains("EXPIRED");

    assertThat(expire.execute()).isGreaterThanOrEqualTo(1);
    Student again = cases.signedInAgain(student);
    cases.status(again).andExpect(jsonPath("$.status").value("EXPIRED"));

    cases.restart(again).andExpect(jsonPath("$.status").value("DRAFT")).andExpect(jsonPath("$.documents.length()").value(0));
    assertThat(storageKeys(student)).isEmpty();
  }

  @Test
  void theInternalStatusEndpointNeedsItsSharedSecret() throws Exception {
    Student student = approvedStudent();
    String path = "/api/v1/internal/students/" + student.id() + "/status";

    mvc.perform(MockMvcRequestBuilders.get(path)).andExpect(status().isUnauthorized());
    mvc.perform(MockMvcRequestBuilders.get(path).header("X-Internal-Token", "wrong")).andExpect(status().isUnauthorized());
    mvc.perform(MockMvcRequestBuilders.get(path).header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.verified").value(true))
        .andExpect(jsonPath("$.school").value("ISTICOM Sousse"))
        .andExpect(jsonPath("$.fieldOfStudy").value("Computer science"))
        .andExpect(jsonPath("$.fullName").isNotEmpty());
    mvc.perform(MockMvcRequestBuilders.get("/api/v1/internal/students/" + UUID.randomUUID() + "/status")
        .header("X-Internal-Token", "test-internal-token")).andExpect(jsonPath("$.status").value("NOT_STARTED"))
        .andExpect(jsonPath("$.verified").value(false));
  }

  /** notification-service asks this without a user token: the shared secret is the only door. */
  @Test
  void theInternalContactEndpointAnswersOnlyWithItsSharedSecret() throws Exception {
    Student student = approvedStudent();
    String path = "/api/v1/internal/users/" + student.id() + "/contact";

    mvc.perform(MockMvcRequestBuilders.get(path)).andExpect(status().isUnauthorized());
    mvc.perform(MockMvcRequestBuilders.get(path).header("X-Internal-Token", "wrong")).andExpect(status().isUnauthorized());
    mvc.perform(MockMvcRequestBuilders.get(path).header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.email").isNotEmpty())
        .andExpect(jsonPath("$.firstName").isNotEmpty()).andExpect(jsonPath("$.locale").isNotEmpty());
  }

  private String standing(Student s) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.get("/api/v1/internal/students/" + s.id() + "/status")
        .header("X-Internal-Token", "test-internal-token").header(HttpHeaders.ACCEPT, "application/json"))
        .andReturn().getResponse().getContentAsString();
  }
}
