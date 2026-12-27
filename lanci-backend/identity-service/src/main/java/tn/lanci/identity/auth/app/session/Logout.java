package tn.lanci.identity.auth.app.session;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.port.TokenPorts.RefreshTokenRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;

/** A-03: sign out = revoke the whole refresh family. Idempotent. */
@Service
@Transactional
public class Logout {

  private final RefreshTokenRepository refreshTokens;
  private final OpaqueTokenGenerator tokens;
  private final Clock clock;

  Logout(RefreshTokenRepository refreshTokens, OpaqueTokenGenerator tokens, Clock clock) {
    this.refreshTokens = refreshTokens;
    this.tokens = tokens;
    this.clock = clock;
  }

  public void execute(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) {
      return;
    }
    refreshTokens
        .findByHash(tokens.hash(rawToken))
        .ifPresent(t -> refreshTokens.revokeFamily(t.familyId(), clock.instant()));
  }
}
