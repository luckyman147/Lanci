package tn.lanci.identity.auth.app.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;

public interface UserRepository {

  Optional<User> findById(UUID id);

  Optional<User> findByEmail(EmailAddress email);

  boolean existsByEmail(EmailAddress email);

  /** Inserts or updates the user together with its profile and roles (one aggregate). */
  void save(User user);

  /**
   * One SQL statement increments the failure counter and locks the account when the limit is
   * reached, so concurrent wrong passwords can neither skip the lock nor lose a count.
   *
   * @return the failure count after this failure
   */
  int registerFailureAtomically(UUID userId, int maxAttempts, Instant lockedUntil);

  /** Other ACTIVE accounts holding this role (used for the last-super-admin rule). */
  long countOtherActiveWithRole(Role role, UUID excludingUserId);

  boolean anyWithRole(Role role);
}
