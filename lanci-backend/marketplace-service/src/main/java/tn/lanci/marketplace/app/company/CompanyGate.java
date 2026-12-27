package tn.lanci.marketplace.app.company;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyStandingRepository;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;

/**
 * Only a verified business may publish. A business that already had a company page when this rule began keeps
 * publishing for a grace period, so nobody is cut off the day it starts.
 */
@Component
public class CompanyGate {

  private final CompanyStandingRepository standing;
  private final CompanyRepository companies;
  private final Clock clock;
  private final boolean required;
  private final Instant introducedAt;
  private final Duration grace;

  CompanyGate(CompanyStandingRepository standing, CompanyRepository companies, Clock clock,
      @Value("${lanci.marketplace.company-verification.required:true}") boolean required,
      @Value("${lanci.marketplace.company-verification.introduced-at:2026-12-21T00:00:00Z}") Instant introducedAt,
      @Value("${lanci.marketplace.company-verification.grace-days:30}") int graceDays) {
    this.standing = standing;
    this.companies = companies;
    this.clock = clock;
    this.required = required;
    this.introducedAt = introducedAt;
    this.grace = Duration.ofDays(graceDays);
  }

  /** @throws MarketException COMPANY_NOT_VERIFIED */
  public void requireVerified(UUID ownerId) {
    if (required && !allowed(ownerId)) {
      throw new MarketException(MarketError.COMPANY_NOT_VERIFIED, "Verify your company before publishing");
    }
  }

  public boolean verified(UUID ownerId) {
    return standing.verifiedUntil(ownerId).map(until -> until.isAfter(clock.instant())).orElse(false);
  }

  private boolean allowed(UUID ownerId) {
    Instant now = clock.instant();
    if (verified(ownerId)) {
      return true;
    }
    boolean existedBefore = companies.createdAt(ownerId).map(created -> created.isBefore(introducedAt)).orElse(false);
    return existedBefore && now.isBefore(introducedAt.plus(grace));
  }
}
