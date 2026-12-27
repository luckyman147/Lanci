package tn.lanci.identity.auth.it.mfa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.infra.security.totp.TotpTestCodes;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.platform.outbox.jdbc.OutboxRelay;

/** The opt-in second step after the password for students and businesses: authenticator app or email code. */
class SecondFactorIT extends IntegrationTestBase {

  private static final String BASE = "/api/v1/auth/second-factor";

  @Autowired OutboxRelay relay;

  // ---- helpers ----

  private String student() throws Exception {
    return sessions.createUser(Role.STUDENT);
  }

  private String codeSentTo(String email) {
    return jdbc.queryForObject("SELECT payload->'secrets'->>'code' FROM outbox_events WHERE type ="
        + " 'user.second-factor-code' AND payload->'data'->>'email' = ? ORDER BY created_at DESC LIMIT 1",
        String.class, email);
  }

  /** Turns the step on with email codes through the settings endpoints. */
  private String enableEmail(String email) throws Exception {
    String token = sessions.accessToken(email, "web");
    sessions.post(BASE + "/email/send", "web", token, Map.of("purpose", "ENABLE")).andExpect(status().isOk())
        .andExpect(jsonPath("$.resendAfterSeconds").value(30));
    sessions.post(BASE + "/email/enable", "web", token, Map.of("code", codeSentTo(email)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(true))
        .andExpect(jsonPath("$.method").value("EMAIL"))
        .andExpect(jsonPath("$.methods[0]").value("EMAIL"));
    clock.advance(Duration.ofSeconds(1)); // outbox rows are ordered by time: keep the next code newer than this one
    return token;
  }

  /** Turns the step on with an authenticator app; returns {accessToken, secret}. */
  private String[] enableTotp(String email) throws Exception {
    String token = sessions.accessToken(email, "web");
    JsonNode setup = sessions.json(sessions.post(BASE + "/totp/setup", "web", token, Map.of())
        .andExpect(status().isOk()).andExpect(jsonPath("$.otpauthUri").value(startsWith("otpauth://totp/LANCI:"))));
    String secret = setup.get("secret").asText();
    assertThat(setup.get("otpauthUri").asText()).contains("secret=" + secret).contains("issuer=LANCI");
    sessions.post(BASE + "/totp/confirm", "web", token, Map.of("code", TotpTestCodes.code(secret, clock.instant())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(true))
        .andExpect(jsonPath("$.method").value("TOTP"))
        .andExpect(jsonPath("$.totpConfigured").value(true))
        .andExpect(jsonPath("$.methods").value(hasItems("TOTP", "EMAIL")));
    return new String[] {token, secret};
  }

  private JsonNode challenge(String email, String app) throws Exception {
    return sessions.json(sessions.login(email, PASSWORD, app, null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("MFA_REQUIRED"))
        .andExpect(jsonPath("$.challengeToken").isNotEmpty())
        .andExpect(header().doesNotExist("Set-Cookie")));
  }

  private ResultActions verify(String challengeToken, String method, String code, String app) throws Exception {
    return sessions.post(BASE + "/login/verify", app, null,
        Map.of("challengeToken", challengeToken, "method", method, "code", code));
  }

  private ResultActions put(String path, String bearer, Object body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.put(path).contentType(MediaType.APPLICATION_JSON)
        .content(mapper.writeValueAsString(body)).header("X-LANCI-App", "web")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearer));
  }

  private static String text(Part part) throws Exception {
    Object content = part.getContent();
    if (content instanceof Multipart multi) {
      StringBuilder all = new StringBuilder();
      for (int i = 0; i < multi.getCount(); i++) {
        all.append(text(multi.getBodyPart(i)));
      }
      return all.toString();
    }
    return String.valueOf(content);
  }

  // ---- tests ----

  @Test
  void theSecondStepIsOffUntilThePersonTurnsItOn() throws Exception {
    String email = student();

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
    sessions.get(BASE, sessions.accessToken(email, "web"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.enabled").value(false))
        .andExpect(jsonPath("$.totpConfigured").value(false));
  }

  @Test
  void anEmailCodeOpensTheSessionOnceAndOnlyOnce() throws Exception {
    String email = student();
    enableEmail(email);

    JsonNode challenge = challenge(email, "web");
    assertThat(challenge.get("methods")).hasSize(1);
    assertThat(challenge.get("preferredMethod").asText()).isEqualTo("EMAIL");
    String token = challenge.get("challengeToken").asText();

    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.expiresInSeconds").value(600));
    String code = codeSentTo(email);
    assertThat(code).matches("\\d{6}");

    verify(token, "EMAIL", code.equals("000000") ? "000001" : "000000", "web")
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
    verify(token, "EMAIL", code, "web")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.user.profile.firstName").value("Test"))
        .andExpect(header().string("Set-Cookie", containsString("lanci_rt=")));
    verify(token, "EMAIL", code, "web")
        .andExpect(status().isGone()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
  }

  @Test
  void theEmailCarriesTheCodeInTheUsersLanguageAndTheSecretIsScrubbedOnceSent() throws Exception {
    String email = student();
    enableEmail(email);
    clock.advance(Duration.ofMinutes(2)); // the mailbox limit (20 a minute) is shared by all tests and counted on this clock
    for (int i = 0; i < 20 && relay.relayOnce() > 0; i++) {
      // deliver what earlier steps queued
    }
    String token = challenge(email, "web").get("challengeToken").asText();
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    String code = codeSentTo(email);

    clock.advance(Duration.ofMinutes(2));
    for (int i = 0; i < 20 && relay.relayOnce() > 0; i++) {
      // send
    }

    var mails = Arrays.stream(MAIL.getReceivedMessages()).filter(m -> {
      try {
        return m.getAllRecipients()[0].toString().equals(email) && m.getSubject().contains("vérification");
      } catch (Exception e) {
        return false;
      }
    }).toList();
    assertThat(mails).hasSize(2); // the code that turned the step on, then the one of this sign-in
    String newest = text(mails.get(1));
    assertThat(newest).contains(code).contains("Bonjour Test,");
    assertThat(jdbc.queryForObject("SELECT payload->'secrets' IS NULL FROM outbox_events WHERE type ="
        + " 'user.second-factor-code' AND payload->'data'->>'email' = ? ORDER BY created_at DESC LIMIT 1",
        Boolean.class, email)).isTrue();
  }

  @Test
  void aChallengeEndsAfterTenMinutes() throws Exception {
    String email = student();
    enableEmail(email);
    String token = challenge(email, "web").get("challengeToken").asText();
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    String code = codeSentTo(email);

    clock.advance(Duration.ofMinutes(11));

    verify(token, "EMAIL", code, "web").andExpect(status().isGone());
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token))
        .andExpect(status().isGone());
  }

  @Test
  void emailsAreRateLimitedPerChallengeWithARetryAfter() throws Exception {
    String email = student();
    enableEmail(email);
    String token = challenge(email, "web").get("challengeToken").asText();

    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token))
        .andExpect(status().isTooManyRequests())
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(header().exists("Retry-After"));

    for (int sent = 2; sent <= 5; sent++) {
      clock.advance(Duration.ofSeconds(31));
      sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    }
    clock.advance(Duration.ofSeconds(31));
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token))
        .andExpect(status().isTooManyRequests());
  }

  @Test
  void aNewCodeReplacesTheOldOne() throws Exception {
    String email = student();
    enableEmail(email);
    String token = challenge(email, "web").get("challengeToken").asText();
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    String first = codeSentTo(email);
    clock.advance(Duration.ofSeconds(31));
    String second;
    do {
      sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
      second = codeSentTo(email);
      clock.advance(Duration.ofSeconds(31));
    } while (second.equals(first));

    verify(token, "EMAIL", first, "web").andExpect(status().isUnauthorized());
    verify(token, "EMAIL", second, "web").andExpect(status().isOk());
  }

  @Test
  void fiveWrongCodesLockTheAccountLikeFiveWrongPasswords() throws Exception {
    String email = student();
    enableEmail(email);
    String token = challenge(email, "web").get("challengeToken").asText();
    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    String code = codeSentTo(email);
    String wrong = code.equals("111111") ? "222222" : "111111";

    for (int i = 0; i < 4; i++) {
      verify(token, "EMAIL", wrong, "web").andExpect(status().isUnauthorized());
    }
    verify(token, "EMAIL", wrong, "web").andExpect(status().isLocked());
    verify(token, "EMAIL", code, "web").andExpect(status().isGone());
  }

  @Test
  void aChallengeOfAnotherAppOrAnUnknownTokenIsRefused() throws Exception {
    String email = student();
    enableEmail(email);
    String token = challenge(email, "web").get("challengeToken").asText();

    verify(token, "EMAIL", "123456", "mobile").andExpect(status().isBadRequest());
    verify("not-a-token", "EMAIL", "123456", "web").andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
  }

  @Test
  void theAuthenticatorAppIsSetUpByQrCodeAndConfirmedByAFirstCode() throws Exception {
    String email = student();
    String token = sessions.accessToken(email, "web");

    String secret = sessions.json(sessions.post(BASE + "/totp/setup", "web", token, Map.of())
        .andExpect(status().isOk())).get("secret").asText();
    // not on until the first code is right
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
    sessions.post(BASE + "/totp/confirm", "web", token, Map.of("code", "000000"))
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());

    sessions.post(BASE + "/totp/confirm", "web", token, Map.of("code", TotpTestCodes.code(secret, clock.instant())))
        .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
    sessions.post(BASE + "/totp/setup", "web", token, Map.of()).andExpect(status().isForbidden());

    clock.advance(Duration.ofSeconds(31));
    JsonNode challenge = challenge(email, "web");
    assertThat(challenge.get("preferredMethod").asText()).isEqualTo("TOTP");
    assertThat(challenge.get("methods")).hasSize(2);
    String challengeToken = challenge.get("challengeToken").asText();

    verify(challengeToken, "TOTP", TotpTestCodes.code(secret, clock.instant()), "web")
        .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isNotEmpty());

    // the same code cannot be used for another sign-in
    String again = challenge(email, "web").get("challengeToken").asText();
    verify(again, "TOTP", TotpTestCodes.code(secret, clock.instant()), "web")
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
  }

  @Test
  void theAuthenticatorAppUserCanStillChooseEmailAtSignIn() throws Exception {
    String email = student();
    enableTotp(email);
    String token = challenge(email, "web").get("challengeToken").asText();

    sessions.post(BASE + "/login/email-code", "web", null, Map.of("challengeToken", token)).andExpect(status().isOk());
    verify(token, "EMAIL", codeSentTo(email), "web").andExpect(status().isOk());
  }

  @Test
  void emailIsNotOfferedAsTotpUntilTheAppIsSetUp() throws Exception {
    String email = student();
    String token = enableEmail(email);

    put(BASE + "/method", token, Map.of("method", "TOTP")).andExpect(status().isUnprocessableEntity());
    String challengeToken = challenge(email, "web").get("challengeToken").asText();
    verify(challengeToken, "TOTP", "123456", "web").andExpect(status().isUnprocessableEntity());
  }

  @Test
  void theMethodOfferedFirstCanBeChanged() throws Exception {
    String email = student();
    String[] totp = enableTotp(email);

    put(BASE + "/method", totp[0], Map.of("method", "EMAIL")).andExpect(status().isOk())
        .andExpect(jsonPath("$.method").value("EMAIL"));
    assertThat(challenge(email, "web").get("preferredMethod").asText()).isEqualTo("EMAIL");
  }

  @Test
  void turningItOffNeedsThePasswordAndACurrentCode() throws Exception {
    String email = student();
    String[] totp = enableTotp(email);
    clock.advance(Duration.ofSeconds(31));
    String code = TotpTestCodes.code(totp[1], clock.instant());

    sessions.post(BASE + "/disable", "web", totp[0], Map.of("password", "wrong-password-1", "method", "TOTP", "code", code))
        .andExpect(status().isUnauthorized());
    sessions.post(BASE + "/disable", "web", totp[0], Map.of("password", PASSWORD, "method", "TOTP", "code", "000000"))
        .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_OTP"));
    sessions.post(BASE + "/disable", "web", totp[0], Map.of("password", PASSWORD, "method", "TOTP", "code", code))
        .andExpect(status().isNoContent());

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
    sessions.get(BASE, sessions.accessToken(email, "web")).andExpect(jsonPath("$.enabled").value(false))
        .andExpect(jsonPath("$.totpConfigured").value(false));
  }

  @Test
  void turningItOffWithAnEmailCodeWorksWhenThePhoneIsLost() throws Exception {
    String email = student();
    String[] totp = enableTotp(email);

    sessions.post(BASE + "/email/send", "web", totp[0], Map.of("purpose", "DISABLE")).andExpect(status().isOk());
    sessions.post(BASE + "/disable", "web", totp[0],
        Map.of("password", PASSWORD, "method", "EMAIL", "code", codeSentTo(email))).andExpect(status().isNoContent());

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
  }

  @Test
  void settingsCannotBeChangedByTeamAccountsOrWithoutSigningIn() throws Exception {
    var staff = sessions.staff(Role.SUPPORT);

    sessions.get(BASE, staff.accessToken()).andExpect(status().isForbidden());
    sessions.post(BASE + "/totp/setup", "backoffice", staff.accessToken(), Map.of()).andExpect(status().isForbidden());
    sessions.get(BASE, null).andExpect(status().isUnauthorized());
  }

  @Test
  void aBusinessCanTurnItOnToo() throws Exception {
    String email = sessions.createUser(Role.BUSINESS);
    enableEmail(email);

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("MFA_REQUIRED"));
  }
}
