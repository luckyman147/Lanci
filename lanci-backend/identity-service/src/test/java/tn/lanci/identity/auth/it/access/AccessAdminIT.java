package tn.lanci.identity.auth.it.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;

/** Team accounts by invitation, and role changes under the guard rails. */
class AccessAdminIT extends IntegrationTestBase {

  private UUID idOf(String email) {
    return jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
  }

  private ResultActions putRoles(String token, UUID target, List<String> roles) throws Exception {
    return mvc.perform(put("/api/v1/admin/access/users/" + target + "/roles")
        .header("Authorization", "Bearer " + token).contentType("application/json")
        .content(mapper.writeValueAsString(Map.of("roles", roles))));
  }

  private int audit(UUID target, String action) {
    return jdbc.queryForObject("SELECT count(*) FROM authz_audit WHERE target_user_id = ? AND action = ?",
        Integer.class, target, action);
  }

  @Test
  void aTeamMemberIsInvitedAndSetsTheirOwnPassword() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    String email = sessions.uniqueEmail();

    sessions.post("/api/v1/admin/access/users", null, admin.accessToken(), Map.of("email", email,
            "firstName", "Sana", "lastName", "Amri", "locale", "fr", "roles", List.of("REVIEWER")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.roles[0]").value("REVIEWER"));

    assertThat(audit(idOf(email), "STAFF_CREATED")).isEqualTo(1);
    sessions.login(email, PASSWORD, "backoffice", null).andExpect(status().isUnauthorized());
    String invite = sessions.outboxToken(email, "user.staff-invited");
    sessions.post("/api/v1/auth/reset-password", null, null, Map.of("token", invite, "newPassword", PASSWORD))
        .andExpect(status().isNoContent());
    sessions.login(email, PASSWORD, "backoffice", null)
        .andExpect(status().isPreconditionRequired())
        .andExpect(jsonPath("$.code").value("MFA_ENROLMENT_REQUIRED"));
  }

  @Test
  void aReviewerCannotAlsoBeAnAdminAndStudentsCannotBecomeTeamMembers() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    UUID reviewer = idOf(sessions.createUser(Role.REVIEWER));
    UUID student = idOf(sessions.createUser(Role.STUDENT));

    putRoles(admin.accessToken(), reviewer, List.of("REVIEWER", "ADMIN"))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ROLE_CONFLICT"));
    putRoles(admin.accessToken(), student, List.of("REVIEWER"))
        .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ROLE_CONFLICT"));
  }

  @Test
  void changingRolesEndsTheirSessionsBumpsTheVersionAndIsAudited() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);
    StaffSession target = sessions.staff(Role.SUPPORT);
    String cookie = sessions.refreshCookie(sessions.staffLogin(target));
    long before = jdbc.queryForObject("SELECT authz_version FROM users WHERE id = ?", Long.class, target.userId());

    putRoles(admin.accessToken(), target.userId(), List.of("ADMIN")).andExpect(status().isNoContent());

    sessions.postWithCookie("/api/v1/auth/refresh", "backoffice", cookie, Map.of())
        .andExpect(status().isUnauthorized());
    assertThat(jdbc.queryForObject("SELECT authz_version FROM users WHERE id = ?", Long.class,
        target.userId())).isEqualTo(before + 1);
    assertThat(audit(target.userId(), "ROLE_ASSIGNED")).isEqualTo(1);
    assertThat(audit(target.userId(), "ROLE_REMOVED")).isEqualTo(1);
  }

  @Test
  void nobodyCanChangeTheirOwnAccess() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);

    putRoles(admin.accessToken(), admin.userId(), List.of("SUPER_ADMIN", "ADMIN"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("ESCALATION_DENIED"));
  }

  @Test
  void theCatalogueIsReadableByTheTeamManager() throws Exception {
    StaffSession admin = sessions.staff(Role.SUPER_ADMIN);

    sessions.get("/api/v1/admin/access/roles", admin.accessToken())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.permissionsByRole.REVIEWER[?(@ == 'identity:document:open')]").exists())
        .andExpect(jsonPath("$.permissionsByRole.SUPER_ADMIN[?(@ == 'identity:document:open')]").doesNotExist());
    sessions.get("/api/v1/admin/access/permissions", admin.accessToken())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[?(@.code == 'identity:document:open')].sealed").value(true));
  }
}
