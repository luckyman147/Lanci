package tn.lanci.marketplace.infra.identity;

import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tn.lanci.marketplace.app.port.MarketPorts.Standing;
import tn.lanci.marketplace.app.port.MarketPorts.StudentDirectory;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.infra.config.MarketProperties;

/**
 * Asks identity-service whether a student is verified right now (architecture v1.3, 4.2). The answer is never
 * cached: a student whose card expired an hour ago must not apply. If identity cannot answer, nobody applies.
 */
@Component
public class IdentityStudentDirectory implements StudentDirectory {

  /** The part of identity's answer this service uses. */
  record Answer(boolean verified, String fullName, String school, String fieldOfStudy) {}

  private final RestClient identity;
  private final String token;

  IdentityStudentDirectory(RestClient identityClient, MarketProperties props) {
    this.identity = identityClient;
    this.token = props.internalToken();
  }

  @Override
  public Standing standing(UUID studentId) {
    try {
      Answer a = identity.get().uri("/api/v1/internal/students/{id}/status", studentId)
          .header("X-Internal-Token", token).retrieve().body(Answer.class);
      if (a == null) {
        throw unavailable();
      }
      return new Standing(a.verified(), a.fullName(), a.school(), a.fieldOfStudy());
    } catch (RestClientException e) {
      throw unavailable();
    }
  }

  private static MarketException unavailable() {
    return new MarketException(MarketError.IDENTITY_UNAVAILABLE, "Could not check your student status, try again");
  }
}
