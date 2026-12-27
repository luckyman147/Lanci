package tn.lanci.identity.auth.infra.security.totp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

class Rfc6238TotpServiceTest {

  /** Base32 of the ASCII secret "12345678901234567890" used by the RFC 6238 test vectors. */
  private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

  private final Rfc6238TotpService totp = new Rfc6238TotpService();

  /** RFC 6238 appendix B (SHA-1); the RFC lists 8 digits, the last 6 are our code. */
  @ParameterizedTest
  @CsvSource({"59,287082", "1111111109,081804", "1111111111,050471", "1234567890,005924",
      "2000000000,279037"})
  void producesTheOfficialTestVectors(long epochSeconds, String expected) {
    assertThat(TotpTestCodes.code(RFC_SECRET, Instant.ofEpochSecond(epochSeconds))).isEqualTo(expected);
  }

  @Test
  void acceptsTheCurrentAndNeighbouringStepsOnly() {
    Instant now = Instant.ofEpochSecond(1_700_000_000L);
    String previous = TotpTestCodes.code(RFC_SECRET, now.minusSeconds(30));
    String twoBack = TotpTestCodes.code(RFC_SECRET, now.minusSeconds(60));

    assertThat(totp.matchingStep(TotpTestCodes.code(RFC_SECRET, now), RFC_SECRET, now)).isPresent();
    assertThat(totp.matchingStep(previous, RFC_SECRET, now)).isPresent();
    assertThat(totp.matchingStep(twoBack, RFC_SECRET, now)).isEmpty();
  }

  @Test
  void rejectsMalformedCodes() {
    Instant now = Instant.ofEpochSecond(1_700_000_000L);
    assertThat(totp.matchingStep("12345", RFC_SECRET, now)).isEmpty();
    assertThat(totp.matchingStep("abcdef", RFC_SECRET, now)).isEmpty();
    assertThat(totp.matchingStep(null, RFC_SECRET, now)).isEmpty();
  }

  @Test
  void newSecretsAreRandomBase32AndTheUriHasTheIssuer() {
    String a = totp.newSecret();
    assertThat(a).matches("[A-Z2-7]{32}").isNotEqualTo(totp.newSecret());
    assertThat(totp.otpauthUri(EmailAddress.of("sana@lanci.tn"), a))
        .startsWith("otpauth://totp/LANCI:sana@lanci.tn?secret=" + a).contains("issuer=LANCI");
  }
}
