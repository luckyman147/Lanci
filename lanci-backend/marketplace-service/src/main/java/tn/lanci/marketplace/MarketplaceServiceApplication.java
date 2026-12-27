package tn.lanci.marketplace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * marketplace-service: company pages, opportunities and applications. From platform-lib it takes only the
 * error format, trace id, clock, security helpers and the outbox (it announces application.received).
 */
@SpringBootApplication(scanBasePackages = {
  "tn.lanci.marketplace", "tn.lanci.platform.error", "tn.lanci.platform.trace", "tn.lanci.platform.time",
  "tn.lanci.platform.security", "tn.lanci.platform.discovery", "tn.lanci.platform.outbox",
  "tn.lanci.platform.response"})
public class MarketplaceServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(MarketplaceServiceApplication.class, args);
  }
}
