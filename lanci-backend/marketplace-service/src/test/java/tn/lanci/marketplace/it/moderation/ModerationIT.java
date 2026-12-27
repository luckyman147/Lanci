package tn.lanci.marketplace.it.moderation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.lanci.marketplace.app.moderation.ModerationRepository;
import tn.lanci.marketplace.it.support.MarketTestBase;
import tn.lanci.marketplace.it.support.TestSecurity;

/** Reports, staff decisions, and a suspended business: what the public sees and who is told. */
class ModerationIT extends MarketTestBase {

  @Autowired JdbcTemplate jdbc;
  @Autowired ModerationRepository moderationRepository;

  private Person staff(String role, String... perms) {
    UUID id = UUID.randomUUID();
    return new Person(id, TestSecurity.staffToken(id, role, List.of(perms)));
  }

  private Person moderator() {
    return staff("SUPPORT", "profile:own:read", "user:read", "opportunity:moderate");
  }

  private String tag() {
    return UUID.randomUUID().toString().substring(0, 8);
  }

  private boolean listed(String tag) throws Exception {
    return !titles(json(call("GET", "/api/v1/opportunities?q=" + tag, null, null))).isEmpty();
  }

  private void report(Person who, String id, String reason, String details) throws Exception {
    call("POST", "/api/v1/opportunities/" + id + "/report", who, Map.of("reason", reason, "details", details))
        .andExpect(status().isNoContent());
  }

  private int events(String type, String opportunityId) {
    return jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE type = ? AND payload::text LIKE ?",
        Integer.class, type, "%" + opportunityId + "%");
  }

  @Test
  void aPersonReportsOnceWithAKnownReason_andNeverTheirOwnOpportunity() throws Exception {
    String t = tag();
    Posted p = postedBy("Report me " + t, "LOGO", "Tunis");
    Person reader = verifiedStudent();

    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/report", reader, Map.of("reason", "RUDE"))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].code").value("INVALID_REASON"));
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/report", reader, Map.of("reason", "OTHER", "details", "no"))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
    report(reader, p.opportunityId(), "SPAM", "Looks like an ad for something else");
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/report", reader, Map.of("reason", "SPAM"))
        .andExpect(status().isConflict());
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/report", p.owner(), Map.of("reason", "SPAM"))
        .andExpect(status().isConflict());
    call("POST", "/api/v1/opportunities/" + UUID.randomUUID() + "/report", reader, Map.of("reason", "SPAM"))
        .andExpect(status().isNotFound());
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/report", null, Map.of("reason", "SPAM"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void onlyModeratorsSeeTheQueue_andTheReporterIsNeverShown() throws Exception {
    String t = tag();
    Posted p = postedBy("Queue " + t, "LOGO", "Tunis");
    report(verifiedStudent(), p.opportunityId(), "MISLEADING", "The budget is not real");
    report(verifiedStudent(), p.opportunityId(), "SPAM", "");

    call("GET", "/api/v1/admin/reports", verifiedStudent(), null).andExpect(status().isForbidden());
    call("GET", "/api/v1/admin/reports", p.owner(), null).andExpect(status().isForbidden());
    call("GET", "/api/v1/admin/reports", staff("REVIEWER", "profile:own:read", "user:read"), null)
        .andExpect(status().isForbidden());

    var queue = json(call("GET", "/api/v1/admin/reports?open=true&size=100", moderator(), null)
        .andExpect(status().isOk()));
    var row = queue.get("items").findParents("title").stream().filter(n -> n.get("title").asText().equals("Queue " + t))
        .findFirst().orElseThrow();
    assertThat(row.get("openReports").asInt()).isEqualTo(2);
    assertThat(row.get("reasons").findValuesAsText("")).isEmpty();
    call("GET", "/api/v1/admin/reports/" + p.opportunityId(), moderator(), null).andExpect(status().isOk())
        .andExpect(jsonPath("$.reports.length()").value(2)).andExpect(jsonPath("$.reports[0].reporterId").doesNotExist())
        .andExpect(jsonPath("$.companyName").value("Café El Medina"));
  }

  @Test
  void hidingTakesTheOpportunityOffTheListAndOffApplying_tellsTheBusinessAndIsLogged_andRestoreBringsItBack()
      throws Exception {
    String t = tag();
    Posted p = postedBy("Hide me " + t, "LOGO", "Tunis");
    Person student = verifiedStudent();
    report(student, p.opportunityId(), "UNSAFE", "Asks for money first");
    Person mod = moderator();
    String url = "/api/v1/admin/reports/" + p.opportunityId();

    call("POST", url + "/hide", mod, Map.of("reason", " ")).andExpect(status().isUnprocessableEntity());
    assertThat(listed(t)).isTrue();
    call("POST", url + "/hide", mod, Map.of("reason", "Asks candidates to pay a fee")).andExpect(status().isNoContent());

    assertThat(listed(t)).isFalse();
    call("GET", "/api/v1/opportunities/" + p.opportunityId(), student, null).andExpect(status().isNotFound());
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", student,
        Map.of("message", "I would like to apply please")).andExpect(status().isConflict());
    call("GET", url, mod, null).andExpect(jsonPath("$.moderation").value("HIDDEN"))
        .andExpect(jsonPath("$.moderationReason").value("Asks candidates to pay a fee"))
        .andExpect(jsonPath("$.reports[0].status").value("ACTIONED"));
    call("GET", "/api/v1/business/opportunities", p.owner(), null).andExpect(jsonPath("$[0].moderation").value("HIDDEN"));
    assertThat(events("opportunity.moderated", p.opportunityId())).isEqualTo(1);
    assertThat(events("audit.recorded", p.opportunityId())).isEqualTo(1);
    call("POST", url + "/hide", mod, Map.of("reason", "twice")).andExpect(status().isConflict());

    call("POST", url + "/restore", mod, Map.of("reason", "The business removed the fee")).andExpect(status().isNoContent());
    assertThat(listed(t)).isTrue();
    assertThat(events("opportunity.moderated", p.opportunityId())).isEqualTo(2);
  }

  @Test
  void removingIsFinalForThePublic_andDismissingKeepsTheOpportunityVisible() throws Exception {
    String t = tag();
    Posted keep = postedBy("Keep " + t, "LOGO", "Tunis");
    Posted drop = postedBy("Drop " + t, "LOGO", "Tunis");
    report(verifiedStudent(), keep.opportunityId(), "SPAM", "");
    report(verifiedStudent(), drop.opportunityId(), "DISCRIMINATION", "Only men can apply");
    Person mod = moderator();

    call("POST", "/api/v1/admin/reports/" + keep.opportunityId() + "/dismiss", mod, Map.of("reason", "Looks normal"))
        .andExpect(status().isNoContent());
    call("POST", "/api/v1/admin/reports/" + keep.opportunityId() + "/dismiss", mod, Map.of("reason", "again"))
        .andExpect(status().isConflict());
    call("POST", "/api/v1/admin/reports/" + drop.opportunityId() + "/remove", mod, Map.of("reason", "Discriminatory"))
        .andExpect(status().isNoContent());

    assertThat(titles(json(call("GET", "/api/v1/opportunities?q=" + t, null, null)))).containsExactly("Keep " + t);
    call("GET", "/api/v1/admin/reports/" + keep.opportunityId(), mod, null)
        .andExpect(jsonPath("$.reports[0].status").value("DISMISSED"));
    var open = json(call("GET", "/api/v1/admin/reports?open=true&size=100", mod, null));
    assertThat(open.get("items").findValuesAsText("title")).doesNotContain("Keep " + t, "Drop " + t);
  }

  @Test
  void aSuspendedBusinessDisappearsFromThePublicList_andComesBackWhenReactivated() throws Exception {
    String t = tag();
    Posted p = postedBy("Suspended " + t, "LOGO", "Tunis");
    assertThat(listed(t)).isTrue();

    moderationRepository.setCompanySuspended(p.owner().id(), true);
    assertThat(listed(t)).isFalse();
    call("GET", "/api/v1/opportunities/" + p.opportunityId(), verifiedStudent(), null).andExpect(status().isNotFound());

    moderationRepository.setCompanySuspended(p.owner().id(), false);
    assertThat(listed(t)).isTrue();
  }

  @Test
  void theCountersAreForStaffWhoReadUsers() throws Exception {
    postedBy("Counted " + tag(), "LOGO", "Tunis");

    call("GET", "/api/v1/admin/marketplace/stats", verifiedStudent(), null).andExpect(status().isForbidden());
    call("GET", "/api/v1/admin/marketplace/stats", staff("REVIEWER", "profile:own:read", "user:read"), null)
        .andExpect(status().isOk()).andExpect(jsonPath("$.opportunitiesByStatus.ACTIVE").exists())
        .andExpect(jsonPath("$.applicationsPerDay.length()").value(14))
        .andExpect(jsonPath("$.companies").value(org.hamcrest.Matchers.greaterThan(0)));
  }
}
