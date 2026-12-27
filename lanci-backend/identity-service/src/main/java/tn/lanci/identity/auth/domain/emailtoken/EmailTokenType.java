package tn.lanci.identity.auth.domain.emailtoken;

import java.time.Duration;

public enum EmailTokenType {
  CONFIRM(Duration.ofHours(24)),
  RESET(Duration.ofHours(1)),
  INVITE(Duration.ofHours(48));

  private final Duration ttl;

  EmailTokenType(Duration ttl) {
    this.ttl = ttl;
  }

  public Duration ttl() {
    return ttl;
  }
}
