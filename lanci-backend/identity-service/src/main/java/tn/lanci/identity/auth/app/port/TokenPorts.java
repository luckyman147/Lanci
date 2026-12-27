package tn.lanci.identity.auth.app.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.identity.auth.domain.credential.TotpSecret;
import tn.lanci.identity.auth.domain.emailtoken.EmailToken;
import tn.lanci.identity.auth.domain.emailtoken.EmailTokenType;
import tn.lanci.identity.auth.domain.session.RefreshToken;

/** Persistence ports for the token-like aggregates. */
public final class TokenPorts {

  private TokenPorts() {}

  public interface RefreshTokenRepository {
    Optional<RefreshToken> findByHash(String tokenHash);

    void save(RefreshToken token);

    /** Revokes every token of the family (reuse detected, logout). */
    void revokeFamily(UUID familyId, Instant now);

    /** Revokes every session of a user (password reset, role change, suspension). */
    void revokeAllForUser(UUID userId, Instant now);
  }

  public interface EmailTokenRepository {
    Optional<EmailToken> findByHash(String tokenHash);

    void save(EmailToken token);

    /** Marks unused tokens of this type for the user as used, so only the newest link works. */
    void invalidateOpen(UUID userId, EmailTokenType type, Instant now);
  }

  public interface TotpSecretRepository {
    Optional<TotpSecret> findByUser(UUID userId);

    void save(TotpSecret secret, Instant now);

    void deleteByUser(UUID userId);
  }
}
