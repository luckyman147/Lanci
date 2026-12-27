package tn.lanci.identity.verification.infra.jobs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.retention.ExpireCards;
import tn.lanci.identity.verification.app.retention.PurgeDocuments;

/** The nightly clean-up: expired cards stop counting, old identity documents are deleted. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "lanci.verification.jobs-enabled", havingValue = "true", matchIfMissing = true)
public class RetentionJobs {

  private static final Logger LOG = LoggerFactory.getLogger(RetentionJobs.class);

  private final ExpireCards expire;
  private final PurgeDocuments purge;

  RetentionJobs(ExpireCards expire, PurgeDocuments purge) {
    this.expire = expire;
    this.purge = purge;
  }

  @Scheduled(cron = "0 15 3 * * *", zone = "Africa/Tunis")
  void nightly() {
    try {
      LOG.info("Expired {} verification cases", expire.execute());
      purge.execute();
    } catch (RuntimeException e) {
      LOG.error("Nightly verification job failed", e);
    }
  }
}
