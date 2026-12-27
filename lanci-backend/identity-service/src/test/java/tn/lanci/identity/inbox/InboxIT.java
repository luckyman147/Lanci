package tn.lanci.identity.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.platform.events.DomainEvent;

/** The bell: entries made from business events, what each person may see, and how they are kept. */
class InboxIT extends IntegrationTestBase {

  @Autowired InboxService inbox;

  private InboxEventListener listener() {
    return new InboxEventListener(inbox);
  }

  private static DomainEvent event(String type, Map<String, Object> data) {
    return new DomainEvent(UUID.randomUUID(), type, Instant.now(), null, data);
  }

  private UUID idOf(String email) {
    return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
  }

  private JsonNode bell(String token) throws Exception {
    return sessions.json(sessions.get("/api/v1/auth/me/inbox", token).andExpect(status().isOk()));
  }

  @Test
  void eachBusinessEventMakesOneEntryForItsRecipientOnly() throws Exception {
    String business = sessions.createUser(Role.BUSINESS);
    String student = sessions.createUser(Role.STUDENT);
    UUID b = idOf(business);
    UUID s = idOf(student);

    listener().onEvent(event(DomainEvent.APPLICATION_RECEIVED, Map.of("businessUserId", b.toString(),
        "opportunityId", "o1", "opportunityTitle", "Logo", "applicantName", "Amine")));
    listener().onEvent(event(DomainEvent.APPLICATION_ACCEPTED, Map.of("studentUserId", s.toString(),
        "applicationId", "a1", "opportunityTitle", "Logo", "businessName", "Cafe Nour")));
    listener().onEvent(event(DomainEvent.JOB_DELIVERED, Map.of("recipientUserId", b.toString(),
        "applicationId", "a1", "opportunityTitle", "Logo", "actorName", "Amine")));
    listener().onEvent(event(DomainEvent.OPPORTUNITY_MODERATED, Map.of("businessUserId", b.toString(),
        "opportunityId", "o1", "opportunityTitle", "Logo", "action", "HIDDEN", "reason", "secret reason")));

    JsonNode businessBell = bell(sessions.accessToken(business, "web"));
    assertThat(businessBell.get("unread").asInt()).isEqualTo(3);
    assertThat(businessBell.get("items").findValuesAsText("type"))
        .containsExactlyInAnyOrder("APPLICATION_RECEIVED", "JOB_DELIVERED", "OPPORTUNITY_HIDDEN");
    JsonNode received = businessBell.get("items").findParents("type").stream()
        .filter(i -> i.get("type").asText().equals("APPLICATION_RECEIVED")).findFirst().orElseThrow();
    assertThat(received.at("/params/applicantName").asText()).isEqualTo("Amine");
    assertThat(received.at("/params/opportunityId").asText()).isEqualTo("o1");
    assertThat(businessBell.toString()).doesNotContain("secret reason"); // the moderation reason stays in the app

    JsonNode studentBell = bell(sessions.accessToken(student, "web"));
    assertThat(studentBell.get("items").findValuesAsText("type")).containsExactly("APPLICATION_ACCEPTED");
  }

  @Test
  void manyMessagesOfOneConversationAreOneEntryWithACount() throws Exception {
    String student = sessions.createUser(Role.STUDENT);
    UUID s = idOf(student);
    Map<String, Object> message = Map.of("recipientUserId", s.toString(), "applicationId", "a1",
        "opportunityTitle", "Logo", "senderName", "Cafe Nour");

    for (int i = 0; i < 3; i++) {
      listener().onEvent(event(DomainEvent.CHAT_MESSAGE, message));
    }
    listener().onEvent(event(DomainEvent.CHAT_MESSAGE, Map.of("recipientUserId", s.toString(), "applicationId", "a2",
        "opportunityTitle", "Web", "senderName", "Other")));

    String token = sessions.accessToken(student, "web");
    JsonNode bell = bell(token);
    assertThat(bell.get("items")).hasSize(2);
    assertThat(bell.get("unread").asInt()).isEqualTo(2);
    JsonNode first = bell.get("items").findParents("type").stream()
        .filter(i -> i.at("/params/applicationId").asText().equals("a1")).findFirst().orElseThrow();
    assertThat(first.at("/params/count").asInt()).isEqualTo(3);

    sessions.post("/api/v1/auth/me/inbox/read-all", "web", token, Map.of()).andExpect(status().isNoContent());
    listener().onEvent(event(DomainEvent.CHAT_MESSAGE, message)); // after reading, a new message is a new entry
    assertThat(bell(token).get("unread").asInt()).isEqualTo(1);
    assertThat(bell(token).get("items")).hasSize(3);
  }

  @Test
  void aBadEventOrAnUnknownPersonIsIgnored() throws Exception {
    listener().onEvent(event(DomainEvent.CHAT_MESSAGE, Map.of("applicationId", "a1")));
    listener().onEvent(event(DomainEvent.CHAT_MESSAGE, Map.of("recipientUserId", "not-an-id")));
    listener().onEvent(event(DomainEvent.CHAT_MESSAGE, Map.of("recipientUserId", UUID.randomUUID().toString(),
        "applicationId", "a1")));
    listener().onEvent(event(DomainEvent.OPPORTUNITY_MODERATED, Map.of("businessUserId", UUID.randomUUID().toString(),
        "action", "SOMETHING")));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM inbox WHERE type = 'CHAT_MESSAGE'", Integer.class)).isZero();
  }

  @Test
  void aPersonMarksTheirOwnEntriesReadAndNeverSomeoneElses() throws Exception {
    String first = sessions.createUser(Role.STUDENT);
    String second = sessions.createUser(Role.STUDENT);
    inbox.add(idOf(first), "JOBS", "JOB_COMPLETED", Map.of("applicationId", "a1"), null);
    inbox.add(idOf(first), "JOBS", "JOB_DELIVERED", Map.of("applicationId", "a2"), null);
    String token = sessions.accessToken(first, "web");
    JsonNode list = bell(token);
    String id = list.get("items").get(0).get("id").asText();

    sessions.get("/api/v1/auth/me/inbox/unread-count", token).andExpect(jsonPath("$.unread").value(2));
    sessions.post("/api/v1/auth/me/inbox/" + id + "/read", "web", sessions.accessToken(second, "web"), Map.of())
        .andExpect(status().isNotFound());
    sessions.post("/api/v1/auth/me/inbox/" + id + "/read", "web", token, Map.of()).andExpect(status().isNoContent());
    sessions.post("/api/v1/auth/me/inbox/" + id + "/read", "web", token, Map.of()).andExpect(status().isNoContent());
    sessions.get("/api/v1/auth/me/inbox/unread-count", token).andExpect(jsonPath("$.unread").value(1));
    assertThat(bell(sessions.accessToken(second, "web")).get("items")).isEmpty();

    sessions.post("/api/v1/auth/me/inbox/read-all", "web", token, Map.of()).andExpect(status().isNoContent());
    sessions.get("/api/v1/auth/me/inbox/unread-count", token).andExpect(jsonPath("$.unread").value(0));
    assertThat(bell(token).get("items")).hasSize(2); // read entries stay in the list
  }

  @Test
  void theBellNeedsASessionAndHonoursTheLimit() throws Exception {
    sessions.get("/api/v1/auth/me/inbox", null).andExpect(status().isUnauthorized());
    String email = sessions.createUser(Role.STUDENT);
    for (int i = 0; i < 5; i++) {
      inbox.add(idOf(email), "JOBS", "JOB_COMPLETED", Map.of("applicationId", "a" + i), null);
    }
    String token = sessions.accessToken(email, "web");

    sessions.get("/api/v1/auth/me/inbox?limit=2", token).andExpect(jsonPath("$.items.length()").value(2))
        .andExpect(jsonPath("$.unread").value(5));
  }

  @Test
  void aPersonKeepsAtMostAHundredEntriesAndNothingOlderThanNinetyDays() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    UUID id = idOf(email);
    for (int i = 0; i < InboxService.KEEP + 5; i++) {
      inbox.add(id, "JOBS", "JOB_COMPLETED", Map.of("applicationId", "a" + i), null);
    }
    assertThat(jdbc.queryForObject("SELECT count(*) FROM inbox WHERE user_id = ?", Integer.class, id))
        .isEqualTo(InboxService.KEEP);

    clock.advance(Duration.ofDays(InboxService.DAYS + 1));
    inbox.add(id, "JOBS", "JOB_COMPLETED", Map.of("applicationId", "new"), null);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM inbox WHERE user_id = ?", Integer.class, id)).isEqualTo(1);
  }
}
