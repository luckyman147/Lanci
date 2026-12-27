package tn.lanci.identity.auth.app.session;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.access.EffectivePermissionResolver;
import tn.lanci.identity.auth.app.port.TokenPorts.RefreshTokenRepository;
import tn.lanci.identity.auth.app.port.UserRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessToken;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessTokenIssuer;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.error.AuthError;
import tn.lanci.identity.auth.domain.error.AuthException;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.session.RefreshToken;
import tn.lanci.identity.auth.domain.session.SessionPolicy;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/**
 * A-03: rotate the refresh token. Reuse of an old token revokes the whole family, except for a
 * 10 second grace window that absorbs parallel refreshes from two tabs or two requests.
 */
@Service
@Transactional(noRollbackFor = AuthException.class)
public class RefreshSession {

  private final RefreshTokenRepository refreshTokens;
  private final UserRepository users;
  private final OpaqueTokenGenerator tokens;
  private final AccessTokenIssuer accessTokens;
  private final EffectivePermissionResolver resolver;
  private final Clock clock;

  RefreshSession(
      RefreshTokenRepository refreshTokens,
      UserRepository users,
      OpaqueTokenGenerator tokens,
      AccessTokenIssuer accessTokens,
      EffectivePermissionResolver resolver,
      Clock clock) {
    this.refreshTokens = refreshTokens;
    this.users = users;
    this.tokens = tokens;
    this.accessTokens = accessTokens;
    this.resolver = resolver;
    this.clock = clock;
  }

  public SessionResult execute(String rawToken, ClientApp app) {
    Instant now = clock.instant();
    RefreshToken current =
        refreshTokens
            .findByHash(tokens.hash(rawToken == null ? "" : rawToken))
            .orElseThrow(RefreshSession::invalid);
    if (current.isRevoked() || current.clientApp() != app) {
      throw invalid();
    }
    if (current.isRotated()) {
      if (current.isWithinGrace(now, SessionPolicy.ROTATION_GRACE)) {
        return graceAnswer(current);
      }
      refreshTokens.revokeFamily(current.familyId(), now); // replay: kill the whole session
      throw invalid();
    }
    if (current.isExpired(now)) {
      throw invalid();
    }
    User user = users.findById(current.userId()).orElseThrow(RefreshSession::invalid);
    if (user.status() != UserStatus.ACTIVE) {
      refreshTokens.revokeFamily(current.familyId(), now);
      throw invalid();
    }

    RawToken next = tokens.newToken();
    RefreshToken successor = current.successor(next.hash(), now, user.requiresMfa());
    current.markRotated(now);
    refreshTokens.save(current);
    refreshTokens.save(successor);

    EffectivePermissions perms = resolver.resolve(user);
    boolean mfa = user.requiresMfa();
    AccessToken access = accessTokens.issue(user.id(), user.roles(), perms, mfa, app);
    return new SessionResult(
        access, next.value(), SessionPolicy.refreshTtl(app, mfa), UserView.of(user, perms, mfa));
  }

  /** The caller lost a race with itself: give a new access token, the new refresh token already exists. */
  private SessionResult graceAnswer(RefreshToken rotated) {
    User user = users.findById(rotated.userId()).orElseThrow(RefreshSession::invalid);
    if (user.status() != UserStatus.ACTIVE) {
      throw invalid();
    }
    EffectivePermissions perms = resolver.resolve(user);
    boolean mfa = user.requiresMfa();
    AccessToken access = accessTokens.issue(user.id(), user.roles(), perms, mfa, rotated.clientApp());
    return new SessionResult(access, null, null, UserView.of(user, perms, mfa));
  }

  private static AuthException invalid() {
    return new AuthException(AuthError.SESSION_INVALID, "Your session has ended. Sign in again.");
  }
}
