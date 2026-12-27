package tn.lanci.identity.verification.api.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.platform.error.ApiProblemException;
import tn.lanci.identity.verification.app.VerificationFacade;
import tn.lanci.identity.verification.app.VerificationModels.StudentStanding;
import tn.lanci.identity.verification.app.config.VerificationProperties;
import tn.lanci.platform.security.permission.PublicEndpoint;

/**
 * Service-to-service: "is this student verified right now?" (architecture v1.3, 4.2). Never routed by
 * the public proxy. Until services have their own tokens it needs a shared secret in {@code
 * X-Internal-Token}; with no secret configured the endpoint does not exist.
 */
@RestController
@RequestMapping("/api/v1/internal/students")
public class InternalStandingController {

  private final VerificationFacade verification;
  private final byte[] secret;

  InternalStandingController(VerificationFacade verification, VerificationProperties props) {
    this.verification = verification;
    this.secret = props.internalToken().getBytes(StandardCharsets.UTF_8);
  }

  @GetMapping("/{id}/status")
  @PublicEndpoint
  public StudentStanding standing(@PathVariable UUID id,
      @RequestHeader(value = "X-Internal-Token", required = false) String token) {
    if (secret.length == 0) {
      throw new ApiProblemException(404, "NOT_FOUND", "Not found", null);
    }
    byte[] given = token == null ? new byte[0] : token.getBytes(StandardCharsets.UTF_8);
    if (!MessageDigest.isEqual(secret, given)) {
      throw new ApiProblemException(401, "UNAUTHORIZED", "Unauthorized", null);
    }
    return verification.standing(id);
  }
}
