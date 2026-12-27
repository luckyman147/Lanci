package tn.lanci.identity.auth.app.session;

import java.time.Clock;
import java.util.Map;
import org.springframework.stereotype.Component;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.identity.auth.app.AuthModels.SessionResult;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.access.EffectivePermissionResolver;
import tn.lanci.identity.auth.app.port.TokenPorts.RefreshTokenRepository;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessToken;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessTokenIssuer;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.OpaqueTokenGenerator;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.RawToken;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.session.RefreshToken;
import tn.lanci.identity.auth.domain.session.SessionPolicy;
import tn.lanci.identity.auth.domain.user.User;

/** Starts a session: a signed access token and the first refresh token of a new family. */
@Component
public class SessionIssuer {

  private final EffectivePermissionResolver resolver;
  private final AccessTokenIssuer accessTokens;
  private final OpaqueTokenGenerator tokens;
  private final RefreshTokenRepository refreshTokens;
  private final AuditLog audit;
  private final Clock clock;

  SessionIssuer(
      EffectivePermissionResolver resolver,
      AccessTokenIssuer accessTokens,
      OpaqueTokenGenerator tokens,
      RefreshTokenRepository refreshTokens,
      AuditLog audit,
      Clock clock) {
    this.resolver = resolver;
    this.accessTokens = accessTokens;
    this.tokens = tokens;
    this.refreshTokens = refreshTokens;
    this.audit = audit;
    this.clock = clock;
  }

  public SessionResult startSession(User user, ClientApp app) {
    EffectivePermissions perms = resolver.resolve(user);
    boolean mfa = user.requiresMfa();
    AccessToken access = accessTokens.issue(user.id(), user.roles(), perms, mfa, app);
    RawToken refresh = tokens.newToken();
    refreshTokens.save(RefreshToken.startFamily(user.id(), app, refresh.hash(), clock.instant(), mfa));
    if (mfa) {
      // staff only: a sign-in to the back office is part of the activity log
      audit.record(user.id(), "STAFF_SIGNED_IN", "USER", user.id().toString(), null, Map.of("app", app.name()));
    }
    return new SessionResult(access, refresh.value(), SessionPolicy.refreshTtl(app, mfa), UserView.of(user, perms, mfa));
  }
}
