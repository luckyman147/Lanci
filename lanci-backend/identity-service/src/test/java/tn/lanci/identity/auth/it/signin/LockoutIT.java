package tn.lanci.identity.auth.it.signin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.auth.it.support.Sessions.PASSWORD;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/** Story A-03: after 5 wrong passwords the account is locked for 15 minutes. */
class LockoutIT extends IntegrationTestBase {

  private void wrongPasswords(String email, int times) throws Exception {
    for (int i = 0; i < times; i++) {
      sessions.login(email, "wrong-password-" + i, "web", null);
    }
  }

  @Test
  void fiveWrongPasswordsLockTheAccountForFifteenMinutes() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    wrongPasswords(email, 4);

    sessions.login(email, "wrong-password-5", "web", null)
        .andExpect(status().isLocked())
        .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"))
        .andExpect(header().exists("Retry-After"));

    sessions.login(email, PASSWORD, "web", null).andExpect(status().isLocked());
    clock.advance(Duration.ofMinutes(14).plusSeconds(59));
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isLocked());
    clock.advance(Duration.ofSeconds(2));
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());
  }

  @Test
  void aSuccessfulSignInResetsTheCounter() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    wrongPasswords(email, 3);
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isOk());

    sessions.login(email, "wrong-password-x", "web", null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.attemptsLeft").value(4));
  }

  @Test
  void aWrongPasswordAfterAnExpiredLockStartsCountingFromZero() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    wrongPasswords(email, 5);
    clock.advance(Duration.ofMinutes(16));

    sessions.login(email, "wrong-password-y", "web", null)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.attemptsLeft").value(4));
  }

  @Test
  void parallelWrongPasswordsCannotSkipTheLock() throws Exception {
    String email = sessions.createUser(Role.STUDENT);
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (int i = 0; i < 12; i++) {
        String wrong = "wrong-password-" + i;
        Callable<Integer> attempt = () -> sessions.login(email, wrong, "web", null)
            .andReturn().getResponse().getStatus();
        results.add(pool.submit(attempt));
      }
      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> f : results) {
        statuses.add(f.get());
      }
      assertThat(statuses).filteredOn(s -> s == 401).hasSizeLessThanOrEqualTo(4);
    } finally {
      pool.shutdownNow();
    }
    assertThat(jdbc.queryForObject("SELECT status FROM users WHERE email = ?", String.class, email))
        .isEqualTo("LOCKED");
    sessions.login(email, PASSWORD, "web", null).andExpect(status().isLocked());
  }
}
