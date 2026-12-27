package tn.lanci.identity.auth.it.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.app.port.AccessPorts.RoleCatalogRepository;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions;

/** Story A-05: each role sees only what its permissions allow, tested for every role. */
class PermissionMatrixIT extends IntegrationTestBase {

  @Autowired RoleCatalogRepository catalog;

  private String tokenFor(Role role) throws Exception {
    return role.isStaff()
        ? sessions.staff(role).accessToken()
        : sessions.accessToken(sessions.createUser(role), "web");
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void theTokenCarriesExactlyTheCataloguePermissionsOfTheRole(Role role) throws Exception {
    String token = tokenFor(role);

    JsonNode me = sessions.json(sessions.get("/api/v1/auth/me", token).andExpect(status().isOk()));

    List<String> actual = new ArrayList<>();
    me.get("permissions").forEach(p -> actual.add(p.asText()));
    assertThat(actual).containsExactlyInAnyOrderElementsOf(catalog.load().permissionsOf(role));
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyTheSuperAdminMayManageTheTeam(Role role) throws Exception {
    String token = tokenFor(role);

    var roles = sessions.get("/api/v1/admin/access/roles", token);
    var create = sessions.post("/api/v1/admin/access/users", null, token,
        Map.of("email", sessions.uniqueEmail(), "firstName", "A", "lastName", "B", "roles", List.of("SUPPORT")));

    if (role == Role.SUPER_ADMIN) {
      roles.andExpect(status().isOk());
      create.andExpect(status().isCreated());
    } else {
      roles.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
      create.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
  }

  @Test
  void anonymousCallersAreRefusedEverywhere() throws Exception {
    sessions.get("/api/v1/admin/access/roles", null).andExpect(status().isUnauthorized());
    sessions.get("/api/v1/auth/me", null).andExpect(status().isUnauthorized());
    sessions.post("/api/v1/admin/access/users", null, null, Map.of()).andExpect(status().isUnauthorized());
    assertThat(Sessions.PASSWORD).isNotBlank();
  }
}
