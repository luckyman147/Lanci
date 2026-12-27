package tn.lanci.identity.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.admin.settings.PlatformSettings;
import tn.lanci.platform.error.ApiProblemException;
import tn.lanci.platform.security.permission.PublicEndpoint;

/**
 * Service-to-service: the current platform settings (key to number). Same shared secret as the other internal
 * endpoints, never routed by the public proxy. Callers cache the answer and fall back to their own defaults.
 */
@RestController
@RequestMapping("/api/v1/internal/settings")
public class InternalSettingsController {

  private final PlatformSettings settings;
  private final byte[] secret;

  InternalSettingsController(PlatformSettings settings, @Value("${lanci.verification.internal-token:}") String token) {
    this.settings = settings;
    this.secret = token.getBytes(StandardCharsets.UTF_8);
  }

  @GetMapping
  @PublicEndpoint
  public Map<String, Integer> all(@RequestHeader(value = "X-Internal-Token", required = false) String token) {
    if (secret.length == 0) {
      throw new ApiProblemException(404, "NOT_FOUND", "Not found", null);
    }
    byte[] given = token == null ? new byte[0] : token.getBytes(StandardCharsets.UTF_8);
    if (!MessageDigest.isEqual(secret, given)) {
      throw new ApiProblemException(401, "UNAUTHORIZED", "Unauthorized", null);
    }
    return settings.values();
  }
}
