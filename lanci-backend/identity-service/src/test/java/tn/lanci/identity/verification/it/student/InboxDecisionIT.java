package tn.lanci.identity.verification.it.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.it.support.VerificationTestBase;

/** The student finds the reviewer's decision in the bell. */
class InboxDecisionIT extends VerificationTestBase {

  @Autowired Cases cases;

  @Test
  void aDecisionOfTheReviewerAppearsInTheStudentsBell() throws Exception {
    var student = cases.submitted();
    UUID caseId = jdbc.queryForObject("SELECT id FROM verification_cases WHERE student_id = ?", UUID.class, student.id());
    var reviewer = sessions.staff(Role.REVIEWER);
    String base = "/api/v1/admin/verification/cases/" + caseId;
    sessions.post(base + "/claim", "backoffice", reviewer.accessToken(), Map.of());
    sessions.post(base + "/approve", "backoffice", reviewer.accessToken(), Map.of()).andExpect(status().isNoContent());

    String token = sessions.accessToken(student.email(), "web");
    JsonNode bell = sessions.json(sessions.get("/api/v1/auth/me/inbox", token).andExpect(status().isOk()));

    assertThat(bell.get("unread").asInt()).isEqualTo(1);
    assertThat(bell.get("items").get(0).get("type").asText()).isEqualTo("VERIFICATION_APPROVED");
  }
}
