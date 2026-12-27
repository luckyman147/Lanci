package tn.lanci.identity.auth.app.port.security;

import java.time.Instant;
import java.util.OptionalLong;
import java.util.UUID;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

/** Technical capabilities the use cases need; implemented in infra. */
public final class SecurityPorts {

  private SecurityPorts() {}

  public interface PasswordHasher {
    String hash(String raw);

    boolean matches(String raw, String hash);

    /** Burns the same time as a real check so unknown emails cannot be told apart by timing. */
    void dummyVerify();
  }

  public interface CommonPasswordList {
    boolean contains(String lowerCasePassword);
  }

  /** A random token (256 bits). Only {@code hash} is stored; {@code value} goes to the user. */
  public record RawToken(String value, String hash) {}

  public interface OpaqueTokenGenerator {
    RawToken newToken();

    /** Hash of a token presented by a client. */
    String hash(String rawValue);
  }

  public record AccessToken(String value, Instant expiresAt) {}

  public interface AccessTokenIssuer {
    /** {@code app} goes into the token as claim "app" (web, mobile or backoffice): which front end the sign-in came from. */
    AccessToken issue(UUID userId, java.util.Set<Role> roles, EffectivePermissions permissions, boolean mfa,
        tn.lanci.identity.auth.domain.session.ClientApp app);

    /** Short, single-purpose token for TOTP enrolment: staff role, mfa=false, no permissions. */
    AccessToken issueEnrolment(UUID userId, java.util.Set<Role> roles);
  }

  public interface TotpService {
    /** Base32 secret, 160 bits. */
    String newSecret();

    String otpauthUri(EmailAddress account, String secret);

    /** @return the time step the code belongs to (tolerance of one step either side), if valid */
    OptionalLong matchingStep(String code, String secret, Instant now);
  }

  public interface SecretCipher {
    String encrypt(String plain);

    String decrypt(String stored);

    String keyId();
  }
}
