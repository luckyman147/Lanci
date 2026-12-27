package tn.lanci.identity.verification.it.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CARD;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.verification.it.support.VerificationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.it.support.Cases.Student;

/** Who may do what, who holds a case, and what a stale session cannot do. */
class ReviewRulesIT extends VerificationTestBase {

  static final String BASE = "/api/v1/admin/verification/cases";

  @Autowired Cases cases;

  private UUID caseOf(Student s) {
    return jdbc.queryForObject("SELECT id FROM verification_cases WHERE student_id = ?", UUID.class, s.id());
  }

  @Test
  void studentsAndSupportCannotTouchTheReviewQueueAtAll() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession support = sessions.staff(Role.SUPPORT);

    sessions.get(BASE, student.token()).andExpect(status().isForbidden());
    sessions.get(BASE, null).andExpect(status().isUnauthorized());
    sessions.get(BASE, support.accessToken()).andExpect(status().isForbidden());
    sessions.get(BASE + "/" + id, support.accessToken()).andExpect(status().isForbidden());
    sessions.post(BASE + "/" + id + "/claim", "backoffice", support.accessToken(), Map.of())
        .andExpect(status().isForbidden());
    sessions.get(BASE + "/" + id + "/documents/" + KIND_CARD, student.token()).andExpect(status().isForbidden());
  }

  @Test
  void theSuperAdminReadsTheQueueButSeesOnlyTheLastCinDigitsAndCannotOpenDocuments() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    String cin = sessions.json(cases.status(student)).get("details").get("cin").asText();
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);

    sessions.get(BASE + "/" + id, admin.accessToken()).andExpect(status().isOk())
        .andExpect(jsonPath("$.details.cin").value("****" + cin.substring(4)));
    sessions.get(BASE + "/" + id + "/documents/" + KIND_CARD, admin.accessToken()).andExpect(status().isForbidden());
    sessions.post(BASE + "/" + id + "/claim", "backoffice", admin.accessToken(), Map.of())
        .andExpect(status().isForbidden());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM document_access_log WHERE case_id = ?", Integer.class, id))
        .isZero();
  }

  @Test
  void theReviewerWhoHoldsTheCaseSeesTheFullCin() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    String cin = sessions.json(cases.status(student)).get("details").get("cin").asText();
    StaffSession reviewer = sessions.staff(Role.REVIEWER);

    sessions.get(BASE + "/" + id, reviewer.accessToken()).andExpect(jsonPath("$.details.cin").value(cin));
  }

  @Test
  void nobodyDecidesOrOpensDocumentsWithoutHoldingTheCase() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession reviewer = sessions.staff(Role.REVIEWER);

    sessions.post(BASE + "/" + id + "/approve", "backoffice", reviewer.accessToken(), Map.of())
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLAIM_REQUIRED"));
    sessions.get(BASE + "/" + id + "/documents/" + KIND_CARD, reviewer.accessToken())
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CLAIM_REQUIRED"));
    cases.status(student).andExpect(jsonPath("$.status").value("PENDING"));
  }

  @Test
  void aClaimExcludesOtherReviewersUntilItRunsOut() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession first = sessions.staff(Role.REVIEWER);
    StaffSession second = sessions.staff(Role.REVIEWER);

    sessions.post(BASE + "/" + id + "/claim", "backoffice", first.accessToken(), Map.of()).andExpect(status().isOk());
    sessions.post(BASE + "/" + id + "/claim", "backoffice", second.accessToken(), Map.of())
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CASE_CLAIMED"));
    sessions.post(BASE + "/" + id + "/approve", "backoffice", second.accessToken(), Map.of())
        .andExpect(status().isConflict());

    clock.advance(Duration.ofMinutes(16));
    StaffSession secondAgain = sessions.staff(Role.REVIEWER);
    sessions.post(BASE + "/" + id + "/claim", "backoffice", secondAgain.accessToken(), Map.of())
        .andExpect(status().isOk());
    // the first reviewer lost the case: a fresh sign-in does not bring it back
    sessions.post(BASE + "/" + id + "/approve", "backoffice", sessions.json(sessions.staffLogin(first))
        .get("accessToken").asText(), Map.of()).andExpect(status().isConflict());
  }

  @Test
  void aSessionOlderThanFiveMinutesMustSignInAgainBeforeOpeningAnIdentityDocument() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    clock.advance(Duration.ofMinutes(6));

    sessions.post(BASE + "/" + id + "/claim", "backoffice", reviewer.accessToken(), Map.of())
        .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("REAUTH_REQUIRED"));

    String fresh = sessions.json(sessions.staffLogin(reviewer)).get("accessToken").asText();
    sessions.post(BASE + "/" + id + "/claim", "backoffice", fresh, Map.of()).andExpect(status().isOk());
  }

  @Test
  void unknownCasesAreNotFound() throws Exception {
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    sessions.get(BASE + "/" + UUID.randomUUID(), reviewer.accessToken()).andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }
}
