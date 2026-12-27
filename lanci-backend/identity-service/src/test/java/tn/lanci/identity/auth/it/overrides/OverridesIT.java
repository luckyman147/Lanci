package tn.lanci.identity.auth.it.overrides;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;

/** Permission overrides, the sealed permission, and the step-up rule for sensitive actions. */
class OverridesIT extends IntegrationTestBase {

  private ResultActions override(StaffSession admin, UUID target, String permission, String effect,
      String expiresAt) throws Exception {
    Map<String, Object> body = expiresAt == null
        ? Map.of("permission", permission, "effect", effect, "reason", "cover for a colleague")
        : Map.of("permission", permission, "effect", effect, "reason", "cover for a colleague",
            "expiresAt", expiresAt);
    return sessions.post("/api/v1/admin/access/users/" + target + "/overrides", null,
        admin.accessToken(), body);
  }

  private ResultActions permissionsAfterSignIn(StaffSession member) throws Exception {
    return sessions.staffLogin(member).andExpect(status().isOk());
  }

  @Test
  void aDenyRemovesAPermissionAndRevokingItBringsItBack() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    StaffSession member = sessions.staff(Role.SUPPORT);
    permissionsAfterSignIn(member).andExpect(jsonPath("$.user.permissions").value(hasItem("user:suspend")));

    String id = sessions.json(override(admin, member.userId(), "user:suspend", "DENY", null)
        .andExpect(status().isCreated())).get("id").asText();

    permissionsAfterSignIn(member)
        .andExpect(jsonPath("$.user.permissions").value(not(hasItem("user:suspend"))));
    mvc.perform(delete("/api/v1/admin/access/users/" + member.userId() + "/overrides/" + id)
        .header("Authorization", "Bearer " + admin.accessToken())).andExpect(status().isNoContent());
    permissionsAfterSignIn(member).andExpect(jsonPath("$.user.permissions").value(hasItem("user:suspend")));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM authz_audit WHERE target_user_id = ?"
        + " AND action IN ('OVERRIDE_DENIED', 'OVERRIDE_REVOKED')", Integer.class, member.userId())).isEqualTo(2);
  }

  @Test
  void aGrantIsTimeBoxedAndEndsOnItsOwn() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    StaffSession member = sessions.staff(Role.SUPPORT);
    String tomorrow = clock.instant().plus(Duration.ofDays(1)).toString();

    override(admin, member.userId(), "catalog:manage", "GRANT", tomorrow).andExpect(status().isCreated());

    permissionsAfterSignIn(member).andExpect(jsonPath("$.user.permissions").value(hasItem("catalog:manage")));
    clock.advance(Duration.ofDays(2));
    permissionsAfterSignIn(member).andExpect(jsonPath("$.user.permissions").value(not(hasItem("catalog:manage"))));
  }

  @Test
  void theDocumentPermissionCanNeverBeGranted() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    StaffSession member = sessions.staff(Role.SUPPORT);

    override(admin, member.userId(), "identity:document:open", "GRANT", clock.instant().plus(Duration.ofDays(1)).toString())
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("SEALED_PERMISSION"));
  }

  @Test
  void aGrantMustExpireWithinThirtyDays() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    StaffSession member = sessions.staff(Role.SUPPORT);

    override(admin, member.userId(), "catalog:manage", "GRANT", clock.instant().plus(Duration.ofDays(31)).toString())
        .andExpect(status().isUnprocessableEntity());
    override(admin, member.userId(), "catalog:manage", "GRANT", null)
        .andExpect(status().isUnprocessableEntity());
  }

  @Test
  void sensitiveActionsNeedARecentlyIssuedToken() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    Map<String, Object> invite = Map.of("email", sessions.uniqueEmail(), "firstName", "A",
        "lastName", "B", "roles", List.of("SUPPORT"));
    clock.advance(Duration.ofMinutes(6));

    sessions.post("/api/v1/admin/access/users", null, admin.accessToken(), invite)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("REAUTH_REQUIRED"));

    String fresh = sessions.json(sessions.staffLogin(admin)).get("accessToken").asText();
    sessions.post("/api/v1/admin/access/users", null, fresh, invite).andExpect(status().isCreated());
  }
}
