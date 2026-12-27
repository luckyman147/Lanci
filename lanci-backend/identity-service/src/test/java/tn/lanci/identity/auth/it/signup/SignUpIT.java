package tn.lanci.identity.auth.it.signup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** Stories A-01 (create an account) and A-02 (confirm the email). */
class SignUpIT extends IntegrationTestBase {

  @Test
  void registerCreatesAPendingAccountAndQueuesTheConfirmationEmail() throws Exception {
    String email = sessions.uniqueEmail();

    sessions.register(email, PASSWORD, "STUDENT")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING_EMAIL"));

    assertThat(sessions.outboxToken(email, "user.registered")).isNotBlank();
    assertThat(jdbc.queryForObject("SELECT terms_version FROM users WHERE email = ?", String.class, email))
        .isEqualTo("2026-12");
    assertThat(jdbc.queryForObject(
        "SELECT count(*) FROM user_profiles p JOIN users u ON u.id = p.user_id WHERE u.email = ?",
        Integer.class, email)).isEqualTo(1);
  }

  @Test
  void weakPasswordsAreRefused() throws Exception {
    sessions.register(sessions.uniqueEmail(), "short1", "STUDENT")
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
    sessions.register(sessions.uniqueEmail(), "password123", "STUDENT")
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].field").value("password"));
  }

  @Test
  void oneEmailCanOnlyBeUsedOnceWhateverTheCase() throws Exception {
    String email = sessions.uniqueEmail();
    sessions.register(email, PASSWORD, "BUSINESS").andExpect(status().isCreated());

    sessions.register(email.toUpperCase(), PASSWORD, "STUDENT")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
  }

  @Test
  void termsMustBeAcceptedAndStaffRolesCannotBeChosen() throws Exception {
    sessions.post("/api/v1/auth/register", null, null, Map.of("firstName", "A", "lastName", "B",
            "email", sessions.uniqueEmail(), "password", PASSWORD, "role", "STUDENT", "locale", "fr",
            "termsAccepted", false))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("TERMS_NOT_ACCEPTED"));
    sessions.register(sessions.uniqueEmail(), PASSWORD, "ADMIN")
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
  }

  @Test
  void theAccountCannotBeUsedUntilTheEmailIsConfirmed() throws Exception {
    String email = sessions.uniqueEmail();
    sessions.register(email, PASSWORD, "STUDENT");

    sessions.login(email, PASSWORD, "web", null)
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("EMAIL_NOT_CONFIRMED"));
  }

  @Test
  void theConfirmationLinkWorksOnceThenTheAccountSignsIn() throws Exception {
    String email = sessions.uniqueEmail();
    sessions.register(email, PASSWORD, "STUDENT");
    String token = sessions.outboxToken(email, "user.registered");

    sessions.post("/api/v1/auth/confirm-email", null, null, Map.of("token", token))
        .andExpect(status().isNoContent());
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
    sessions.post("/api/v1/auth/confirm-email", null, null, Map.of("token", token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
  }

  @Test
  void theConfirmationLinkExpiresAfter24HoursAndCanBeResent() throws Exception {
    String email = sessions.uniqueEmail();
    sessions.register(email, PASSWORD, "STUDENT");
    String token = sessions.outboxToken(email, "user.registered");

    clock.advance(Duration.ofHours(24).plusSeconds(1));
    sessions.post("/api/v1/auth/confirm-email", null, null, Map.of("token", token))
        .andExpect(status().isGone())
        .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));

    sessions.post("/api/v1/auth/resend-confirmation", null, null, Map.of("email", email))
        .andExpect(status().isAccepted());
    String fresh = sessions.outboxToken(email, "user.confirmation-resent");
    sessions.post("/api/v1/auth/confirm-email", null, null, Map.of("token", fresh))
        .andExpect(status().isNoContent());
  }

  @Test
  void resendNeverRevealsWhetherTheAccountExists() throws Exception {
    sessions.post("/api/v1/auth/resend-confirmation", null, null, Map.of("email", "nobody@example.tn"))
        .andExpect(status().isAccepted());
  }
}
