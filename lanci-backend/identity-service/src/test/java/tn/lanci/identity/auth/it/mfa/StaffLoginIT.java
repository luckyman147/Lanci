package tn.lanci.identity.auth.it.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.infra.security.totp.TotpTestCodes;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;

/** Story BO-01: no back-office access without the code from the authenticator app. */
class StaffLoginIT extends IntegrationTestBase {

  @Test
  void theFirstSignInNeedsEnrolmentAndTheEnrolmentTokenOpensNothingElse() throws Exception {
    String email = sessions.createUser(Role.REVIEWER);

    String enrolment = sessions.json(sessions.login(email, PASSWORD, "backoffice", null)
        .andExpect(status().isPreconditionRequired())
        .andExpect(jsonPath("$.code").value("MFA_ENROLMENT_REQUIRED"))).get("enrolmentToken").asText();

    sessions.get("/api/v1/auth/me", enrolment)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
  }

  @Test
  void afterEnrolmentTheCodeIsRequiredAndTheTokenCarriesMfa() throws Exception {
    StaffSession staff = sessions.staff(Role.REVIEWER);
    clock.advance(Duration.ofSeconds(31));

    sessions.login(staff.email(), PASSWORD, "backoffice", null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
    sessions.login(staff.email(), PASSWORD, "backoffice", "000000")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_OTP"));
    sessions.login(staff.email(), PASSWORD, "backoffice",
            TotpTestCodes.code(staff.totpSecret(), clock.instant()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.mfa").value(true))
        .andExpect(jsonPath("$.user.permissions[?(@ == 'identity:document:open')]").exists());
  }

  @Test
  void aCodeCannotBeUsedTwice() throws Exception {
    StaffSession staff = sessions.staff(Role.SUPPORT);
    sessions.staffLogin(staff).andExpect(status().isOk());

    String sameStepCode = TotpTestCodes.code(staff.totpSecret(), clock.instant());
    sessions.login(staff.email(), PASSWORD, "backoffice", sameStepCode)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("INVALID_OTP"));
  }

  @Test
  void wrongCodesCountTowardsTheLockout() throws Exception {
    StaffSession staff = sessions.staff(Role.ADMIN);
    clock.advance(Duration.ofSeconds(31));
    for (int i = 0; i < 4; i++) {
      sessions.login(staff.email(), PASSWORD, "backoffice", "00000" + i);
    }

    sessions.login(staff.email(), PASSWORD, "backoffice", "000009").andExpect(status().isLocked());
  }

  @Test
  void anIdleTeamSessionEndsAfterThirtyMinutes() throws Exception {
    StaffSession staff = sessions.staff(Role.SUPPORT);
    String cookie = sessions.refreshCookie(sessions.staffLogin(staff));

    clock.advance(Duration.ofMinutes(31));

    sessions.postWithCookie("/api/v1/auth/refresh", "backoffice", cookie, Map.of())
        .andExpect(status().isUnauthorized());
  }

  @Test
  void aBusyTeamSessionStillEndsAfterEightHours() throws Exception {
    StaffSession staff = sessions.staff(Role.SUPPORT);
    String cookie = sessions.refreshCookie(sessions.staffLogin(staff));
    Duration elapsed = Duration.ZERO;

    while (true) {
      clock.advance(Duration.ofMinutes(25));
      elapsed = elapsed.plusMinutes(25);
      var result = sessions.postWithCookie("/api/v1/auth/refresh", "backoffice", cookie, Map.of());
      if (result.andReturn().getResponse().getStatus() == 401) {
        break;
      }
      cookie = sessions.refreshCookie(result);
      assertThat(elapsed).isLessThan(Duration.ofHours(9));
    }
    assertThat(elapsed).isBetween(Duration.ofHours(7), Duration.ofHours(8).plusMinutes(30));
  }
}
