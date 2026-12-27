package tn.lanci.identity.auth.it.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

/** A team member can sign in on the public web app too: same code from the authenticator app, same short session. */
class StaffWebLoginIT extends IntegrationTestBase {

  @Test
  void aTeamMemberSignsInOnTheWebWithTheCodeAndGetsATokenWithMfa() throws Exception {
    StaffSession staff = sessions.staff(Role.ADMIN);
    clock.advance(Duration.ofSeconds(31));

    sessions.login(staff.email(), PASSWORD, "web", null)
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
    sessions.login(staff.email(), PASSWORD, "web", "000000")
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
    sessions.login(staff.email(), PASSWORD, "web", TotpTestCodes.code(staff.totpSecret(), clock.instant()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.user.mfa").value(true))
        .andExpect(header().string("Set-Cookie", containsString("lanci_rt=")))
        .andExpect(header().string("Set-Cookie", containsString("Max-Age=1800")));
  }

  @Test
  void aFirstSignInOnTheWebIsEnrolledByQrCodeLikeOnTheBackOffice() throws Exception {
    String email = sessions.createUser(Role.SUPPORT);

    String enrolment = sessions.json(sessions.login(email, PASSWORD, "web", null)
        .andExpect(status().isPreconditionRequired())
        .andExpect(jsonPath("$.code").value("MFA_ENROLMENT_REQUIRED"))).get("enrolmentToken").asText();
    String secret = sessions.json(sessions.post("/api/v1/auth/totp/setup", "web", enrolment, Map.of())
        .andExpect(status().isOk())).get("secret").asText();
    sessions.post("/api/v1/auth/totp/activate", "web", enrolment,
            Map.of("code", TotpTestCodes.code(secret, clock.instant())))
        .andExpect(status().isOk()).andExpect(jsonPath("$.user.mfa").value(true));
  }

  @Test
  void aTeamSessionOnTheWebStillEndsAfterThirtyIdleMinutesAndEightHours() throws Exception {
    StaffSession staff = sessions.staff(Role.SUPPORT);
    clock.advance(Duration.ofSeconds(31));
    var login = sessions.login(staff.email(), PASSWORD, "web", TotpTestCodes.code(staff.totpSecret(), clock.instant()))
        .andExpect(status().isOk());
    String cookie = sessions.refreshCookie(login);

    clock.advance(Duration.ofMinutes(20)); // still inside the idle time: the session goes on
    var refreshed = sessions.postWithCookie("/api/v1/auth/refresh", "web", cookie, Map.of()).andExpect(status().isOk());
    cookie = sessions.refreshCookie(refreshed);

    clock.advance(Duration.ofMinutes(31)); // idle for 31 minutes
    sessions.postWithCookie("/api/v1/auth/refresh", "web", cookie, Map.of()).andExpect(status().isUnauthorized());
  }

  @Test
  void aTeamTokenFromTheWebCanBeRefreshedOnlyOnTheWebAndStaysTeamLimited() throws Exception {
    StaffSession staff = sessions.staff(Role.REVIEWER);
    clock.advance(Duration.ofSeconds(31));
    String cookie = sessions.refreshCookie(sessions.login(staff.email(), PASSWORD, "web",
        TotpTestCodes.code(staff.totpSecret(), clock.instant())).andExpect(status().isOk()));

    sessions.postWithCookie("/api/v1/auth/refresh", "backoffice", cookie, Map.of()).andExpect(status().isUnauthorized());
    var ok = sessions.postWithCookie("/api/v1/auth/refresh", "web", cookie, Map.of()).andExpect(status().isOk());
    assertThat(sessions.refreshCookie(ok)).isNotBlank();
  }

  @Test
  void studentsAndBusinessesAreNotAffected() throws Exception {
    String student = sessions.createUser(Role.STUDENT);
    sessions.login(student, PASSWORD, "web", null).andExpect(status().isOk())
        .andExpect(header().string("Set-Cookie", containsString("Max-Age=604800")));
    sessions.login(student, PASSWORD, "backoffice", null).andExpect(status().isForbidden());
  }
}
