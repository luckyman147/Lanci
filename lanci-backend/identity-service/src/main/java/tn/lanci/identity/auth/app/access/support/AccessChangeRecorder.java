package tn.lanci.identity.auth.app.access.support;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Component;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.identity.auth.app.port.AccessPorts.AuthzAuditRepository;
import tn.lanci.identity.auth.app.port.TokenPorts.RefreshTokenRepository;
import tn.lanci.identity.auth.domain.access.audit.AuthzAction;
import tn.lanci.identity.auth.domain.access.audit.AuthzAuditEvent;
import tn.lanci.identity.auth.domain.user.User;

/**
 * The consequences of every access change, in the caller's transaction: an audit row (access trail and the
 * activity log of the back office) and, when wanted, the end of the target's sessions so old permissions
 * disappear at the next refresh.
 */
@Component
public class AccessChangeRecorder {

  private final AuthzAuditRepository audit;
  private final AuditLog activity;
  private final RefreshTokenRepository refreshTokens;
  private final Clock clock;

  AccessChangeRecorder(AuthzAuditRepository audit, AuditLog activity, RefreshTokenRepository refreshTokens,
      Clock clock) {
    this.audit = audit;
    this.activity = activity;
    this.refreshTokens = refreshTokens;
    this.clock = clock;
  }

  public void record(User actor, User target, AuthzAction action, Map<String, Object> detail) {
    audit.append(AuthzAuditEvent.of(actor.id(), target.id(), action, detail, clock.instant()));
    Object reason = detail.get("reason");
    activity.record(actor.id(), action.name(), "USER", target.id().toString(),
        reason == null ? null : reason.toString(), detail);
  }

  public void endSessions(User target) {
    Instant now = clock.instant();
    refreshTokens.revokeAllForUser(target.id(), now);
  }
}
