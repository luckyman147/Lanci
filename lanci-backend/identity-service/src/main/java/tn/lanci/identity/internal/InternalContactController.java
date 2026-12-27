package tn.lanci.identity.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.auth.app.AuthFacade;
import tn.lanci.identity.auth.app.AuthModels.UserView;
import tn.lanci.identity.auth.app.preferences.AccountPreferences;
import tn.lanci.platform.error.ApiProblemException;
import tn.lanci.platform.security.permission.PublicEndpoint;

/**
 * Service-to-service: where to write to a user (email, first name, language). Used by notification-service to
 * turn "tell this user" into an address, so other services never need to hold email addresses. Same shared
 * secret as the standing endpoint; never routed by the public proxy; absent when no secret is configured.
 */
@RestController
@RequestMapping("/api/v1/internal/users")
public class InternalContactController {

  /** Only what is needed to send a message. */
  public record Contact(String email, String firstName, String locale, java.util.List<String> muted) {}

  private final AuthFacade auth;
  private final AccountPreferences preferences;
  private final byte[] secret;

  InternalContactController(AuthFacade auth, AccountPreferences preferences, @Value("${lanci.verification.internal-token:}") String token) {
    this.auth = auth;
    this.preferences = preferences;
    this.secret = token.getBytes(StandardCharsets.UTF_8);
  }

  @GetMapping("/{id}/contact")
  @PublicEndpoint
  public Contact contact(@PathVariable UUID id,
      @RequestHeader(value = "X-Internal-Token", required = false) String token) {
    if (secret.length == 0) {
      throw new ApiProblemException(404, "NOT_FOUND", "Not found", null);
    }
    byte[] given = token == null ? new byte[0] : token.getBytes(StandardCharsets.UTF_8);
    if (!MessageDigest.isEqual(secret, given)) {
      throw new ApiProblemException(401, "UNAUTHORIZED", "Unauthorized", null);
    }
    UserView user = auth.me(id);
    return new Contact(user.email(), user.profile().firstName(), user.profile().locale(),
        preferences.mutedOf(id).stream().map(Enum::name).sorted().toList());
  }
}
