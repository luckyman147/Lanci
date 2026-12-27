package tn.lanci.identity.auth.api.jwks;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.infra.security.jwt.JwtKeys;
import tn.lanci.platform.response.NoEnvelope;
import tn.lanci.platform.security.permission.PublicEndpoint;

/** Publishes the public key so every other service can validate access tokens by itself (a standard format: no envelope). */
@NoEnvelope
@RestController
public class JwksController {

  private final JwtKeys keys;

  JwksController(JwtKeys keys) {
    this.keys = keys;
  }

  @PublicEndpoint
  @GetMapping("/.well-known/jwks.json")
  public Map<String, Object> jwks() {
    return keys.publicJwks().toJSONObject();
  }
}
