package tn.lanci.identity.auth.it.access;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.auth.app.port.AccessPorts.RoleCatalogRepository;
import tn.lanci.identity.auth.domain.access.permission.RoleCatalog;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/**
 * The seeded role to permission map must equal the PRD "Who can do what" table (PRD page 17),
 * cell by cell. The table is written out here by hand, independent of the migration.
 */
class PrdMatrixIT extends IntegrationTestBase {

  private static final Role[] COLUMNS =
      {Role.REVIEWER, Role.SUPPORT, Role.ADMIN, Role.SUPER_ADMIN};

  /** permission, then Yes/No for Reviewer, Support, Admin, Super-admin. */
  private static final String[][] PRD = {
    {"identity:document:open", "Y", "N", "N", "N"}, // Open identity documents
    {"verification:decide", "Y", "N", "N", "Y"}, // Approve or reject a student
    {"user:read", "Y", "Y", "Y", "Y"}, // See users and their status
    {"user:suspend", "N", "Y", "Y", "Y"}, // Suspend or reactivate a user
    {"opportunity:moderate", "N", "Y", "Y", "Y"}, // Hide or remove an opportunity
    {"catalog:manage", "N", "N", "Y", "Y"}, // Manage lists and settings
    {"team:manage", "N", "N", "N", "Y"}, // Create team accounts and roles
    {"audit:read", "N", "N", "Y", "Y"}, // Read the activity log
  };

  @Autowired RoleCatalogRepository catalogRepository;

  @Test
  void everyCellOfThePrdTableMatches() {
    RoleCatalog catalog = catalogRepository.load();
    for (String[] row : PRD) {
      for (int i = 0; i < COLUMNS.length; i++) {
        boolean expected = row[i + 1].equals("Y");
        assertThat(catalog.permissionsOf(COLUMNS[i]).contains(row[0]))
            .as("%s for %s", row[0], COLUMNS[i]).isEqualTo(expected);
      }
    }
  }

  @Test
  void onlyTheReviewerRoleCarriesTheSealedDocumentPermission() {
    RoleCatalog catalog = catalogRepository.load();
    assertThat(catalog.isSealed("identity:document:open")).isTrue();
    for (Role role : Role.values()) {
      assertThat(catalog.permissionsOf(role).contains("identity:document:open"))
          .as(role.name()).isEqualTo(role == Role.REVIEWER);
    }
  }

  @Test
  void studentsAndBusinessesHaveNoTeamPermissions() {
    RoleCatalog catalog = catalogRepository.load();
    for (String[] row : PRD) {
      assertThat(catalog.permissionsOf(Role.STUDENT)).doesNotContain(row[0]);
      assertThat(catalog.permissionsOf(Role.BUSINESS)).doesNotContain(row[0]);
    }
  }
}
