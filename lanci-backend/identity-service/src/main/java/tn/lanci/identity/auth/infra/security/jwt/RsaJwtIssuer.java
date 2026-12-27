package tn.lanci.identity.auth.infra.security.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.config.AuthProperties;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessToken;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.AccessTokenIssuer;
import tn.lanci.identity.auth.domain.access.permission.EffectivePermissions;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.session.ClientApp;
import tn.lanci.identity.auth.domain.session.SessionPolicy;

/**
 * Signs the access tokens (RS256): sub, roles, perms, mfa, iat, exp, jti plus issuer and audience.
 * The verification status is deliberately not in the token (architecture v1.3, section 4.2).
 */
@Component
public class RsaJwtIssuer implements AccessTokenIssuer {

  private final JwtKeys keys;
  private final AuthProperties props;
  private final Clock clock;

  RsaJwtIssuer(JwtKeys keys, AuthProperties props, Clock clock) {
    this.keys = keys;
    this.props = props;
    this.clock = clock;
  }

  @Override
  public AccessToken issue(UUID userId, Set<Role> roles, EffectivePermissions permissions, boolean mfa,
      ClientApp app) {
    return sign(userId, roles, permissions.sorted(), mfa, SessionPolicy.ACCESS_TTL, null, app);
  }

  @Override
  public AccessToken issueEnrolment(UUID userId, Set<Role> roles) {
    return sign(userId, roles, List.of(), false, SessionPolicy.ENROLMENT_TOKEN_TTL, "mfa-enroll", null);
  }

  private AccessToken sign(UUID userId, Set<Role> roles, List<String> perms, boolean mfa,
      Duration ttl, String use, ClientApp app) {
    Instant now = clock.instant();
    Instant expires = now.plus(ttl);
    JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
        .issuer(props.issuer()).audience(props.audience()).subject(userId.toString())
        .claim("roles", roles.stream().map(Role::name).sorted().toList())
        .claim("perms", perms).claim("mfa", mfa)
        .issueTime(Date.from(now)).expirationTime(Date.from(expires))
        .jwtID(UUID.randomUUID().toString());
    if (use != null) {
      claims.claim("use", use);
    }
    if (app != null) {
      claims.claim("app", app.name().toLowerCase(java.util.Locale.ROOT));
    }
    try {
      SignedJWT jwt = new SignedJWT(
          new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(keys.signingKey().getKeyID()).build(),
          claims.build());
      jwt.sign(new RSASSASigner(keys.signingKey()));
      return new AccessToken(jwt.serialize(), expires);
    } catch (JOSEException e) {
      throw new IllegalStateException("Cannot sign the access token", e);
    }
  }
}
