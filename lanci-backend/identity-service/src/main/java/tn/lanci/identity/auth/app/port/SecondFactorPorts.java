package tn.lanci.identity.auth.app.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge;
import tn.lanci.identity.auth.domain.credential.SecondFactorChallenge.Purpose;
import tn.lanci.identity.auth.domain.credential.SecondFactorMethod;

/** Persistence ports of the second step (students and businesses; staff always use the authenticator app). */
public final class SecondFactorPorts {

  private SecondFactorPorts() {}

  public record Setting(UUID userId, boolean enabled, SecondFactorMethod preferred) {}

  public interface SettingRepository {
    Optional<Setting> find(UUID userId);

    void save(Setting setting, Instant now);

    void delete(UUID userId);
  }

  public interface ChallengeRepository {
    void save(SecondFactorChallenge challenge);

    Optional<SecondFactorChallenge> findByTokenHash(String tokenHash);

    /** The newest challenge of this purpose (settings changes have no token). */
    Optional<SecondFactorChallenge> findLatest(UUID userId, Purpose purpose);

    /** Emails sent for this user since the given time, over all challenges (a cap against mail flooding). */
    int sendsSince(UUID userId, Instant since);
  }
}
