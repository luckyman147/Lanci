package tn.lanci.identity.verification.it.support;

import org.junit.jupiter.api.AfterEach;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;

/**
 * Decisions queue an email each. Those events are removed after every test so that the outbox tests
 * of the auth module, which drain the whole outbox, never wait for mail they did not ask for.
 */
public abstract class VerificationTestBase extends IntegrationTestBase {

  @AfterEach
  void removeDecisionEvents() {
    jdbc.update("DELETE FROM outbox_events WHERE type = 'verification.decided'");
  }
}
