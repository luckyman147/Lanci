package tn.lanci.identity.company;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Nightly: the documents of companies decided more than 30 days ago are deleted. */
@Component
@ConditionalOnProperty(name = "lanci.verification.jobs-enabled", havingValue = "true", matchIfMissing = true)
class CompanyRetentionJob {

  private static final Logger LOG = LoggerFactory.getLogger(CompanyRetentionJob.class);

  private final CompanyVerificationService verification;

  CompanyRetentionJob(CompanyVerificationService verification) {
    this.verification = verification;
  }

  @Scheduled(cron = "0 45 3 * * *", zone = "Africa/Tunis")
  void nightly() {
    try {
      LOG.info("Deleted the documents of {} company cases", verification.purge());
    } catch (RuntimeException e) {
      LOG.error("Nightly company verification clean-up failed", e);
    }
  }
}
