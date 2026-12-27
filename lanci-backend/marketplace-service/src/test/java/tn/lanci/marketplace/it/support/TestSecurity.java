package tn.lanci.marketplace.it.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import tn.lanci.marketplace.app.port.MarketPorts.Standing;
import tn.lanci.marketplace.app.port.MarketPorts.StudentDirectory;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;

/** Tokens signed with a key the test holds, and an identity-service that answers what the test says. */
@TestConfiguration
@Profile("test-keys")
public class TestSecurity {

  static final RSAPublicKey PUBLIC;
  static final RSAPrivateKey PRIVATE;

  static {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      KeyPair pair = generator.generateKeyPair();
      PUBLIC = (RSAPublicKey) pair.getPublic();
      PRIVATE = (RSAPrivateKey) pair.getPrivate();
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  static final List<String> BUSINESS = List.of("profile:own:read", "opportunity:browse", "business:own:manage",
      "opportunity:own:manage", "application:received:read", "application:received:decide", "chat:own:use",
      "job:received:decide", "review:own:write", "report:own:create");
  static final List<String> STUDENT = List.of("profile:own:read", "opportunity:browse", "verification:own:submit",
      "application:own:create", "application:own:read", "portfolio:own:manage", "chat:own:use",
      "job:own:deliver", "review:own:write", "report:own:create");

  /** What identity-service says about each student, set by the tests. */
  public static final class FakeStudents implements StudentDirectory {
    public final Map<UUID, Standing> standings = new ConcurrentHashMap<>();
    public volatile boolean down;

    @Override
    public Standing standing(UUID studentId) {
      if (down) {
        throw new MarketException(MarketError.IDENTITY_UNAVAILABLE, "down");
      }
      return standings.getOrDefault(studentId, new Standing(false, null, null, null));
    }
  }

  @Bean
  JwtDecoder testDecoder() {
    return NimbusJwtDecoder.withPublicKey(PUBLIC).build();
  }

  @Bean
  @Primary
  FakeStudents fakeStudents() {
    return new FakeStudents();
  }

  /** The settings staff may change; tests set the values, no identity-service is called. */
  public static final class FixedSettings implements tn.lanci.marketplace.app.settings.PlatformSettings {
    public volatile int chatMax = DEFAULT_CHAT_MAX_PER_MINUTE;
    public volatile int reviewDays = DEFAULT_REVIEWS_PUBLIC_AFTER_DAYS;

    @Override
    public int chatMaxPerMinute() {
      return chatMax;
    }

    @Override
    public int reviewsPublicAfterDays() {
      return reviewDays;
    }
  }

  @Bean
  @Primary
  FixedSettings fixedSettings() {
    return new FixedSettings();
  }

  /** What a staff member of the back office holds: a second step was done, so mfa is true. */
  public static String staffToken(UUID userId, String role, List<String> perms) {
    return sign(userId, role, perms, true);
  }

  /** A signed access token like the ones identity-service issues. */
  public static String token(UUID userId, String role, List<String> perms) {
    return sign(userId, role, perms, false);
  }

  private static String sign(UUID userId, String role, List<String> perms, boolean mfa) {
    try {
      Instant now = Instant.now();
      JWTClaimsSet claims = new JWTClaimsSet.Builder().subject(userId.toString()).issuer("https://auth.lanci.tn")
          .audience("lanci-api").claim("roles", List.of(role)).claim("perms", perms).claim("mfa", mfa)
          .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(900))).jwtID(UUID.randomUUID().toString())
          .build();
      SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
      jwt.sign(new RSASSASigner(PRIVATE));
      return jwt.serialize();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }
}
