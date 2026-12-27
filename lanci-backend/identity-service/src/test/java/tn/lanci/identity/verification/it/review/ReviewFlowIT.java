package tn.lanci.identity.verification.it.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CARD;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CIN_BACK;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CIN_FRONT;

import java.util.Arrays;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.verification.it.support.VerificationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.it.support.Cases.Student;
import tn.lanci.platform.outbox.jdbc.OutboxRelay;

/** V-05, V-06, V-09: a reviewer claims a case, opens the documents, decides; the student is told. */
class ReviewFlowIT extends VerificationTestBase {

  static final String BASE = "/api/v1/admin/verification/cases";

  @Autowired Cases cases;
  @Autowired OutboxRelay relay;

  UUID caseOf(Student s) {
    return jdbc.queryForObject("SELECT id FROM verification_cases WHERE student_id = ?", UUID.class, s.id());
  }

  @Test
  void aReviewerApprovesACaseAndTheStudentBecomesVerified() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession reviewer = sessions.staff(Role.REVIEWER);

    sessions.get(BASE + "?tab=PENDING", reviewer.accessToken()).andExpect(status().isOk())
        .andExpect(jsonPath("$.items[?(@.caseId=='" + id + "')].school").value("ISTICOM Sousse"));
    sessions.post(BASE + "/" + id + "/claim", "backoffice", reviewer.accessToken(), Map.of())
        .andExpect(status().isOk()).andExpect(jsonPath("$.claim.reviewerId").value(reviewer.userId().toString()))
        .andExpect(jsonPath("$.checks.length()").value(5));

    for (String kind : new String[] {KIND_CARD, KIND_CIN_FRONT, KIND_CIN_BACK}) {
      var response = sessions.get(BASE + "/" + id + "/documents/" + kind, reviewer.accessToken())
          .andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/jpeg"))
          .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
          .andReturn().getResponse().getContentAsByteArray();
      assertThat(Arrays.copyOf(response, 3)).containsExactly((byte) 0xFF, (byte) 0xD8, (byte) 0xFF);
    }
    assertThat(jdbc.queryForObject("SELECT count(*) FROM document_access_log WHERE case_id = ? AND reviewer_id = ?",
        Integer.class, id, reviewer.userId())).isEqualTo(3);

    sessions.post(BASE + "/" + id + "/approve", "backoffice", reviewer.accessToken(), Map.of())
        .andExpect(status().isNoContent());

    cases.status(student).andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.validUntil").isNotEmpty());
    assertThat(jdbc.queryForObject("SELECT payload->'data'->>'decision' FROM outbox_events WHERE type ="
        + " 'verification.decided' AND payload->'data'->>'studentId' = ?", String.class, student.id().toString()))
        .isEqualTo("APPROVED");
    sessions.get(BASE + "?tab=DECIDED_TODAY", reviewer.accessToken())
        .andExpect(jsonPath("$.items[?(@.caseId=='" + id + "')]").isNotEmpty());
  }

  @Test
  void theStudentGetsAnEmailWhenTheDecisionIsMade() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    sessions.post(BASE + "/" + id + "/claim", "backoffice", reviewer.accessToken(), Map.of());
    sessions.post(BASE + "/" + id + "/reject", "backoffice", reviewer.accessToken(),
        Map.of("reason", "UNREADABLE")).andExpect(status().isNoContent());

    // only this test's mail is delivered: other events are marked sent so the rate limit is not reached
    jdbc.update("UPDATE outbox_events SET status = 'SENT' WHERE status = 'NEW' AND NOT (type = 'verification.decided'"
        + " AND payload->'data'->>'studentId' = ?)", student.id().toString());
    relay.relayOnce();

    boolean sent = Arrays.stream(MAIL.getReceivedMessages()).anyMatch(m -> {
      try {
        return m.getAllRecipients()[0].toString().equals(student.email())
            && m.getSubject().contains("pas pu approuver");
      } catch (Exception e) {
        return false;
      }
    });
    assertThat(sent).isTrue();
  }

  @Test
  void aRejectionNeedsAReasonAndTheStudentSeesItAndCanTryAgain() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    sessions.post(BASE + "/" + id + "/claim", "backoffice", reviewer.accessToken(), Map.of());

    sessions.post(BASE + "/" + id + "/reject", "backoffice", reviewer.accessToken(), Map.of("note", "no reason"))
        .andExpect(status().isUnprocessableEntity());
    sessions.post(BASE + "/" + id + "/reject", "backoffice", reviewer.accessToken(),
        Map.of("reason", "EXPIRED_CARD", "note", "The card shows 2025/2026")).andExpect(status().isNoContent());

    cases.status(student).andExpect(jsonPath("$.status").value("REJECTED"))
        .andExpect(jsonPath("$.decision.reasonCode").value("EXPIRED_CARD"))
        .andExpect(jsonPath("$.decision.note").value("The card shows 2025/2026"))
        .andExpect(jsonPath("$.attempt").value(1));

    cases.restart(student).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.attempt").value(2)).andExpect(jsonPath("$.documents.length()").value(3));
    cases.submit(student).andExpect(status().isAccepted());
  }

  @Test
  void escalatingFlagsTheCaseForASeniorReviewerAndKeepsItPending() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    sessions.post(BASE + "/" + id + "/claim", "backoffice", reviewer.accessToken(), Map.of());

    sessions.post(BASE + "/" + id + "/escalate", "backoffice", reviewer.accessToken(), Map.of("note", "stamp looks off"))
        .andExpect(status().isNoContent());

    cases.status(student).andExpect(jsonPath("$.status").value("PENDING"));
    sessions.get(BASE + "?tab=ESCALATED", reviewer.accessToken())
        .andExpect(jsonPath("$.items[?(@.caseId=='" + id + "')]").isNotEmpty());
    sessions.get(BASE + "?tab=PENDING", reviewer.accessToken())
        .andExpect(jsonPath("$.items[?(@.caseId=='" + id + "')]").isEmpty());
  }

  @Test
  void theQueueFindsACaseByNameOrByTheFullCinWithoutDecryptingAnything() throws Exception {
    Student student = cases.submitted();
    UUID id = caseOf(student);
    String cin = sessions.json(cases.status(student)).get("details").get("cin").asText();
    StaffSession reviewer = sessions.staff(Role.REVIEWER);

    sessions.get(BASE + "?tab=PENDING&q=" + student.fullName().split(" ")[0].toLowerCase(), reviewer.accessToken())
        .andExpect(jsonPath("$.items[?(@.caseId=='" + id + "')]").isNotEmpty());
    sessions.get(BASE + "?tab=PENDING&q=" + cin, reviewer.accessToken())
        .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].caseId").value(id.toString()));
    sessions.get(BASE + "?tab=PENDING&q=zzzz-nobody", reviewer.accessToken())
        .andExpect(jsonPath("$.items.length()").value(0));
  }
}
