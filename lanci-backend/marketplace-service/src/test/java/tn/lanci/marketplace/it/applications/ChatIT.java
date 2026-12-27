package tn.lanci.marketplace.it.applications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** After the business accepts a candidate, the two can talk; nobody else can, and nothing is possible before. */
class ChatIT extends MarketTestBase {

  @Autowired JdbcTemplate jdbc;

  private static final Map<String, Object> BASE = Map.of("message", "I have designed three logos for local shops.");

  private String applyAndFindId(Posted p, Person student) throws Exception {
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", student, BASE)
        .andExpect(status().isCreated());
    return json(call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", p.owner(), null))
        .get(0).get("id").asText();
  }

  private void answer(Person owner, String id, String status) throws Exception {
    call("POST", "/api/v1/business/applications/" + id + "/answer", owner, Map.of("status", status))
        .andExpect(status().isNoContent());
  }

  private String accepted(Posted p, Person student) throws Exception {
    String id = applyAndFindId(p, student);
    answer(p.owner(), id, "SHORTLISTED");
    answer(p.owner(), id, "ACCEPTED");
    return id;
  }

  private static String url(String id) {
    return "/api/v1/applications/" + id + "/messages";
  }

  @Test
  void theChatIsClosedUntilTheApplicationIsAccepted() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = applyAndFindId(p, s);

    call("POST", url(id), s, Map.of("body", "hello")).andExpect(status().isConflict());
    call("POST", url(id), p.owner(), Map.of("body", "hello")).andExpect(status().isConflict());
  }

  @Test
  void bothSidesTalkAfterTheAcceptance_andSeeWhoWroteWhat() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);

    call("POST", url(id), p.owner(), Map.of("body", "  Welcome, can we start Monday?  "))
        .andExpect(status().isCreated()).andExpect(jsonPath("$.mine").value(true))
        .andExpect(jsonPath("$.body").value("Welcome, can we start Monday?"));
    call("POST", url(id), s, Map.of("body", "Yes, Monday works.")).andExpect(status().isCreated());

    var list = json(call("GET", url(id), s, null));
    assertThat(list).hasSize(2);
    assertThat(list.get(0).get("mine").asBoolean()).isFalse();
    assertThat(list.get(1).get("mine").asBoolean()).isTrue();
    // only what is newer than a moment is returned when the screen refreshes
    var none = json(call("GET", url(id) + "?after=" + list.get(1).get("createdAt").asText(), s, null));
    assertThat(none).isEmpty();
  }

  @Test
  void aThirdPersonCannotReadOrWrite_andTheStudentOfAnotherApplicationNeither() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);

    Person stranger = verifiedStudent();
    call("GET", url(id), stranger, null).andExpect(status().isNotFound());
    call("POST", url(id), stranger, Map.of("body", "hi")).andExpect(status().isNotFound());

    Person otherBusiness = business();
    call("PUT", "/api/v1/company/me", otherBusiness, company());
    call("GET", url(id), otherBusiness, null).andExpect(status().isNotFound());
    call("GET", url(id), null, null).andExpect(status().isUnauthorized());
  }

  @Test
  void unreadIsCountedForTheOtherSideAndClearedWhenRead() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);

    call("POST", url(id), p.owner(), Map.of("body", "one")).andExpect(status().isCreated());
    call("POST", url(id), p.owner(), Map.of("body", "two")).andExpect(status().isCreated());

    call("GET", "/api/v1/applications/unread", s, null).andExpect(jsonPath("$.count").value(2));
    call("GET", "/api/v1/applications/unread", p.owner(), null).andExpect(jsonPath("$.count").value(0));
    call("GET", "/api/v1/applications/conversations", s, null).andExpect(jsonPath("$[0].unread").value(2))
        .andExpect(jsonPath("$[0].lastBody").value("two"));

    call("POST", url(id) + "/read", s, null).andExpect(status().isNoContent());
    call("GET", "/api/v1/applications/unread", s, null).andExpect(jsonPath("$.count").value(0));
  }

  @Test
  void emptyOrTooLongMessagesAreRefused_andTheEventsLeaveNoText() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);

    call("POST", url(id), s, Map.of("body", "   ")).andExpect(status().isUnprocessableEntity());
    call("POST", url(id), s, Map.of("body", "x".repeat(2001))).andExpect(status().isUnprocessableEntity());

    call("POST", url(id), s, Map.of("body", "secret words")).andExpect(status().isCreated());
    Long events = jdbc.queryForObject(
        "SELECT count(*) FROM outbox_events WHERE type IN ('application.accepted','chat.message')"
            + " AND payload::text LIKE ?", Long.class, "%" + id + "%");
    assertThat(events).isEqualTo(2);
    Long leaks = jdbc.queryForObject(
        "SELECT count(*) FROM outbox_events WHERE payload::text LIKE '%secret words%'", Long.class);
    assertThat(leaks).isZero();
  }

  @Test
  void aStudentCannotFloodTheChat() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    String id = accepted(p, s);

    for (int i = 0; i < 30; i++) {
      call("POST", url(id), s, Map.of("body", "m" + i)).andExpect(status().isCreated());
    }
    call("POST", url(id), s, Map.of("body", "one more")).andExpect(status().isTooManyRequests());
  }
}
