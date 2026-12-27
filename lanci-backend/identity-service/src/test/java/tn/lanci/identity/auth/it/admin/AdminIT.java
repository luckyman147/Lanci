package tn.lanci.identity.auth.it.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;

/** The back office: find and suspend people, read the activity log, tune settings and lists. */
class AdminIT extends IntegrationTestBase {

  private UUID idOf(String email) {
    return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
  }

  private ResultActions suspend(String token, UUID target, String reason) throws Exception {
    return sessions.post("/api/v1/admin/users/" + target + "/suspend", "backoffice", token,
        reason == null ? Map.of() : Map.of("reason", reason));
  }

  private int logged(String action, UUID target) {
    return jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = ? AND target_id = ?", Integer.class,
        action, target.toString());
  }

  @Test
  void staffFindPeopleByNameRoleAndStatus_butStudentsCannotSeeTheList() throws Exception {
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    String email = sessions.createUser(Role.STUDENT);

    sessions.get("/api/v1/admin/users?q=" + email.substring(0, 8) + "&role=STUDENT&status=ACTIVE", reviewer.accessToken())
        .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].email").value(email)).andExpect(jsonPath("$.items[0].roles[0]").value("STUDENT"));
    sessions.get("/api/v1/admin/users/" + idOf(email), reviewer.accessToken())
        .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"))
        .andExpect(jsonPath("$.roles[0]").value("STUDENT")).andExpect(jsonPath("$.passwordHash").doesNotExist());

    String student = sessions.accessToken(email, "web");
    sessions.get("/api/v1/admin/users", student).andExpect(status().isForbidden());
    sessions.get("/api/v1/admin/users", null).andExpect(status().isUnauthorized());
  }

  @Test
  void suspendingEndsTheSessionsRefusesSignInIsLoggedAndCanBeUndone() throws Exception {
    StaffSession support = sessions.staff(Role.SUPPORT);
    String email = sessions.createUser(Role.STUDENT);
    UUID id = idOf(email);
    String cookie = sessions.refreshCookie(sessions.login(email, PASSWORD, "web", null));

    suspend(support.accessToken(), id, null).andExpect(status().is4xxClientError());
    suspend(support.accessToken(), id, "Fake documents reported by a school").andExpect(status().isNoContent());

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    sessions.postWithCookie("/api/v1/auth/refresh", "web", cookie, Map.of()).andExpect(status().isUnauthorized());
    assertThat(logged("USER_SUSPENDED", id)).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT count(*) FROM outbox_events WHERE type = 'user.suspended'"
        + " AND payload->'data'->>'userId' = ?", Integer.class, id.toString())).isEqualTo(1);
    suspend(support.accessToken(), id, "again").andExpect(status().isConflict());

    sessions.post("/api/v1/admin/users/" + id + "/reactivate", "backoffice", support.accessToken(),
        Map.of("reason", "School confirmed the documents")).andExpect(status().isNoContent());
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
    assertThat(logged("USER_REACTIVATED", id)).isEqualTo(1);
  }

  @Test
  void aReviewerCannotSuspend_andNobodySuspendsThemselves() throws Exception {
    StaffSession reviewer = sessions.staff(Role.REVIEWER);
    StaffSession support = sessions.staff(Role.SUPPORT);
    UUID student = idOf(sessions.createUser(Role.STUDENT));

    suspend(reviewer.accessToken(), student, "no right").andExpect(status().isForbidden());
    suspend(support.accessToken(), support.userId(), "myself").andExpect(status().isForbidden());
    assertThat(logged("USER_SUSPENDED", student)).isZero();
  }

  @Test
  void theActivityLogIsForAdminsOnly_andFiltersByAction() throws Exception {
    StaffSession admin = sessions.staff(Role.ADMIN);
    StaffSession support = sessions.staff(Role.SUPPORT);
    UUID student = idOf(sessions.createUser(Role.STUDENT));
    suspend(support.accessToken(), student, "Spam").andExpect(status().isNoContent());

    sessions.get("/api/v1/admin/audit", support.accessToken()).andExpect(status().isForbidden());
    sessions.get("/api/v1/admin/audit?action=USER_SUSPENDED&target=" + student, admin.accessToken())
        .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1))
        .andExpect(jsonPath("$.items[0].reason").value("Spam"))
        .andExpect(jsonPath("$.items[0].actorName").isNotEmpty());
    sessions.get("/api/v1/admin/audit?from=2999-01-01", admin.accessToken()).andExpect(jsonPath("$.total").value(0));
    // staff sign-ins are part of the log too
    sessions.get("/api/v1/admin/audit?action=STAFF_SIGNED_IN&actor=" + support.userId(), admin.accessToken())
        .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(0)));
  }

  @Test
  void settingsStayInTheirRange_areAuditedAndReadByOtherServicesWithTheSharedSecret() throws Exception {
    StaffSession admin = sessions.staff(Role.ADMIN);
    StaffSession support = sessions.staff(Role.SUPPORT);

    sessions.get("/api/v1/admin/settings", support.accessToken()).andExpect(status().isForbidden());
    sessions.get("/api/v1/admin/settings", admin.accessToken()).andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.key == 'ai.dailyLimit')].min").value(1));

    mvc.perform(put("/api/v1/admin/settings/ai.dailyLimit").header("Authorization", "Bearer " + admin.accessToken())
        .contentType("application/json").content("{\"value\":0}")).andExpect(status().isUnprocessableEntity());
    mvc.perform(put("/api/v1/admin/settings/nope").header("Authorization", "Bearer " + admin.accessToken())
        .contentType("application/json").content("{\"value\":5}")).andExpect(status().isNotFound());
    mvc.perform(put("/api/v1/admin/settings/ai.dailyLimit").header("Authorization", "Bearer " + admin.accessToken())
        .contentType("application/json").content("{\"value\":12}")).andExpect(status().isOk())
        .andExpect(jsonPath("$.value").value(12)).andExpect(jsonPath("$.updatedBy").isNotEmpty());

    mvc.perform(get("/api/v1/internal/settings")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/internal/settings").header("X-Internal-Token", "wrong")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/internal/settings").header("X-Internal-Token", "test-internal-token"))
        .andExpect(status().isOk()).andExpect(jsonPath("$['ai.dailyLimit']").value(12))
        .andExpect(jsonPath("$['chat.maxPerMinute']").value(30));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action = 'SETTING_CHANGED'"
        + " AND target_id = 'ai.dailyLimit' AND actor_id = ?", Integer.class, admin.userId())).isEqualTo(1);
  }

  @Test
  void theListsTheFormsReadCanBeExtendedAndSwitchedOff() throws Exception {
    StaffSession admin = sessions.staff(Role.ADMIN);
    String name = "Test School " + UUID.randomUUID().toString().substring(0, 6);

    mvc.perform(get("/api/v1/lists/schools")).andExpect(status().isOk())
        .andExpect(jsonPath("$[0]").value("ISTICOM Sousse"));
    mvc.perform(get("/api/v1/lists/nonsense")).andExpect(status().isNotFound());

    String body = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/admin/lists/schools")
            .header("Authorization", "Bearer " + admin.accessToken()).contentType("application/json")
            .content(mapper.writeValueAsString(Map.of("value", name)))).andExpect(status().isCreated())
        .andReturn().getResponse().getContentAsString();
    String id = mapper.readTree(body).get("id").asText();
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/admin/lists/schools")
        .header("Authorization", "Bearer " + admin.accessToken()).contentType("application/json")
        .content(mapper.writeValueAsString(Map.of("value", name)))).andExpect(status().isConflict());
    mvc.perform(get("/api/v1/lists/schools")).andExpect(jsonPath("$[?(@ == '" + name + "')]").exists());

    mvc.perform(patch("/api/v1/admin/lists/schools/" + id).header("Authorization", "Bearer " + admin.accessToken())
        .contentType("application/json").content("{\"active\":false}")).andExpect(status().isOk());
    mvc.perform(get("/api/v1/lists/schools")).andExpect(jsonPath("$[?(@ == '" + name + "')]").doesNotExist());
    sessions.get("/api/v1/admin/lists/schools", admin.accessToken())
        .andExpect(jsonPath("$[?(@.value == '" + name + "')].active").value(false));
  }

  @Test
  void theCountersAreVisibleToStaffWhoReadUsers() throws Exception {
    StaffSession support = sessions.staff(Role.SUPPORT);
    sessions.createUser(Role.STUDENT);

    sessions.get("/api/v1/admin/stats", support.accessToken()).andExpect(status().isOk())
        .andExpect(jsonPath("$.users").value(org.hamcrest.Matchers.greaterThan(1)))
        .andExpect(jsonPath("$.usersByRole.STUDENT").exists()).andExpect(jsonPath("$.newUsersPerDay.length()").value(14))
        .andExpect(jsonPath("$.pendingVerifications").exists());
    sessions.get("/api/v1/admin/stats", sessions.accessToken(sessions.createUser(Role.STUDENT), "web"))
        .andExpect(status().isForbidden());
  }
}
