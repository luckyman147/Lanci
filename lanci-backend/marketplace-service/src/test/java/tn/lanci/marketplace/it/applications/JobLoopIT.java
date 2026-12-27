package tn.lanci.marketplace.it.applications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** Accepted, delivered, confirmed (or sent back), then reviewed by both sides. */
class JobLoopIT extends MarketTestBase {

  @Autowired JdbcTemplate jdbc;

  private static final String LINK = "https://drive.example.com/logo-final";

  private String accepted(Posted p, Person student) throws Exception {
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", student,
        Map.of("message", "I have designed three logos for local shops.")).andExpect(status().isCreated());
    String id = json(call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", p.owner(), null))
        .get(0).get("id").asText();
    for (String st : new String[] {"SHORTLISTED", "ACCEPTED"}) {
      call("POST", "/api/v1/business/applications/" + id + "/answer", p.owner(), Map.of("status", st))
          .andExpect(status().isNoContent());
    }
    return id;
  }

  private void deliver(Person s, String id) throws Exception {
    call("POST", "/api/v1/applications/" + id + "/delivery", s, Map.of("note", "Final files attached.", "link", LINK))
        .andExpect(status().isNoContent());
  }

  private String completed(Posted p, Person s) throws Exception {
    String id = accepted(p, s);
    deliver(s, id);
    call("POST", "/api/v1/business/applications/" + id + "/confirm", p.owner(), null).andExpect(status().isNoContent());
    return id;
  }

  @Test
  void theStudentDeliversAndTheBusinessSeesIt_onlyWhileTheJobGoesOn() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);

    call("POST", "/api/v1/applications/" + id + "/delivery", s, Map.of("note", "x", "link", "http://not-secure.example"))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].code").value("LINK_FORMAT"));
    call("POST", "/api/v1/applications/" + id + "/delivery", s, Map.of("note", "  ", "link", LINK))
        .andExpect(status().isUnprocessableEntity());
    call("POST", "/api/v1/applications/" + id + "/delivery", p.owner(), Map.of("note", "x", "link", LINK))
        .andExpect(status().isForbidden());

    deliver(s, id);
    call("GET", "/api/v1/applications/" + id + "/job", p.owner(), null).andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DELIVERED")).andExpect(jsonPath("$.delivery.link").value(LINK))
        .andExpect(jsonPath("$.iAmStudent").value(false));
    call("POST", "/api/v1/applications/" + id + "/delivery", s, Map.of("note", "again", "link", LINK))
        .andExpect(status().isConflict());
  }

  @Test
  void theBusinessCanSendTheWorkBack_thenConfirmTheNewDelivery() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);
    deliver(s, id);

    call("POST", "/api/v1/business/applications/" + id + "/changes", p.owner(), Map.of("note", "Please make it blue."))
        .andExpect(status().isNoContent());
    call("GET", "/api/v1/applications/" + id + "/job", s, null).andExpect(jsonPath("$.status").value("ACCEPTED"))
        .andExpect(jsonPath("$.delivery.changesNote").value("Please make it blue."));
    call("POST", "/api/v1/business/applications/" + id + "/confirm", p.owner(), null).andExpect(status().isConflict());

    deliver(s, id);
    call("POST", "/api/v1/business/applications/" + id + "/confirm", p.owner(), null).andExpect(status().isNoContent());
    call("GET", "/api/v1/applications/" + id + "/job", s, null).andExpect(jsonPath("$.status").value("COMPLETED"));
    call("POST", "/api/v1/business/applications/" + id + "/confirm", p.owner(), null).andExpect(status().isConflict());
  }

  @Test
  void aStrangerSeesNoJob_andThereIsNoJobBeforeTheAcceptance() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", s,
        Map.of("message", "I have designed three logos for local shops.")).andExpect(status().isCreated());
    String id = json(call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", p.owner(), null))
        .get(0).get("id").asText();
    call("GET", "/api/v1/applications/" + id + "/job", s, null).andExpect(status().isNotFound());

    for (String st : new String[] {"SHORTLISTED", "ACCEPTED"}) {
      call("POST", "/api/v1/business/applications/" + id + "/answer", p.owner(), Map.of("status", st));
    }
    call("GET", "/api/v1/applications/" + id + "/job", verifiedStudent(), null).andExpect(status().isNotFound());
    Person other = business();
    call("PUT", "/api/v1/company/me", other, company());
    call("POST", "/api/v1/business/applications/" + id + "/confirm", other, null).andExpect(status().isNotFound());
  }

  @Test
  void reviewsAreOpenOnlyAfterCompletion_oncePerSide_withStarsInRange() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);
    String url = "/api/v1/applications/" + id + "/review";

    call("POST", url, s, Map.of("stars", 5, "comment", "too early")).andExpect(status().isConflict());
    deliver(s, id);
    call("POST", "/api/v1/business/applications/" + id + "/confirm", p.owner(), null).andExpect(status().isNoContent());

    call("POST", url, s, Map.of("stars", 6)).andExpect(status().isUnprocessableEntity());
    call("POST", url, s, Map.of("stars", 5, "comment", "x".repeat(501))).andExpect(status().isUnprocessableEntity());
    call("POST", url, s, Map.of("stars", 5, "comment", "Great and clear business")).andExpect(status().isNoContent());
    call("POST", url, s, Map.of("stars", 1)).andExpect(status().isConflict());
    call("POST", url, verifiedStudent(), Map.of("stars", 5)).andExpect(status().isNotFound());
  }

  @Test
  void aReviewIsPrivateUntilTheOtherSideWrites_orFourteenDaysPass() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = completed(p, s);
    String studentId = jdbc.queryForObject("SELECT student_id::text FROM applications WHERE id = ?::uuid", String.class, id);
    String url = "/api/v1/applications/" + id + "/review";

    call("POST", url, p.owner(), Map.of("stars", 4, "comment", "Good work, a bit late")).andExpect(status().isNoContent());
    call("GET", "/api/v1/reviews/students/" + studentId, p.owner(), null).andExpect(jsonPath("$.count").value(0));
    call("GET", "/api/v1/applications/" + id + "/job", s, null).andExpect(jsonPath("$.theirReview").doesNotExist());

    call("POST", url, s, Map.of("stars", 5, "comment", "Clear brief")).andExpect(status().isNoContent());
    call("GET", "/api/v1/reviews/students/" + studentId, s, null).andExpect(jsonPath("$.count").value(1))
        .andExpect(jsonPath("$.average").value(4.0)).andExpect(jsonPath("$.items[0].authorRole").value("BUSINESS"));
    call("GET", "/api/v1/applications/" + id + "/job", s, null).andExpect(jsonPath("$.theirReview.stars").value(4))
        .andExpect(jsonPath("$.myReview.stars").value(5));

    // a lone review becomes public after 14 days
    Posted q = postedBy("Print", "PRINT", "Sfax");
    Person t = verifiedStudent();
    String id2 = completed(q, t);
    call("POST", "/api/v1/applications/" + id2 + "/review", q.owner(), Map.of("stars", 2)).andExpect(status().isNoContent());
    String t2 = jdbc.queryForObject("SELECT student_id::text FROM applications WHERE id = ?::uuid", String.class, id2);
    call("GET", "/api/v1/reviews/students/" + t2, q.owner(), null).andExpect(jsonPath("$.count").value(0));
    jdbc.update("UPDATE reviews SET created_at = now() - interval '15 days' WHERE application_id = ?::uuid", id2);
    call("GET", "/api/v1/reviews/students/" + t2, q.owner(), null).andExpect(jsonPath("$.count").value(1))
        .andExpect(jsonPath("$.average").value(2.0));
  }

  @Test
  void eachStepAnnouncesItselfWithoutTheNoteOrTheLink() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);
    deliver(s, id);
    call("POST", "/api/v1/business/applications/" + id + "/changes", p.owner(), Map.of("note", "private feedback"))
        .andExpect(status().isNoContent());
    deliver(s, id);
    call("POST", "/api/v1/business/applications/" + id + "/confirm", p.owner(), null).andExpect(status().isNoContent());

    Long events = jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE type LIKE 'job.%'"
        + " AND payload::text LIKE ?", Long.class, "%" + id + "%");
    assertThat(events).isEqualTo(4); // delivered, changes-requested, delivered, completed
    Long leaks = jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE payload::text LIKE ? OR payload::text LIKE ?",
        Long.class, "%private feedback%", "%drive.example.com%");
    assertThat(leaks).isZero();
  }
}
