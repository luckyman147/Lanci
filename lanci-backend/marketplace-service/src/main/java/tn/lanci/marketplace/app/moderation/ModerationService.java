package tn.lanci.marketplace.app.moderation;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.moderation.ModerationRepository.Detail;
import tn.lanci.marketplace.app.moderation.ModerationRepository.QueuePage;
import tn.lanci.marketplace.app.moderation.ModerationRepository.Stats;
import tn.lanci.marketplace.app.moderation.ModerationRepository.Target;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.moderation.ModerationRules;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.outbox.Outbox;

/**
 * People report an opportunity; staff dismiss the reports, or hide, remove or restore the opportunity with a
 * reason. Every decision is announced in the same transaction: the business is told, and the action goes to the
 * activity log of the back office. The reporter is never shown to anyone.
 */
@Service
@Transactional
public class ModerationService {

  private final ModerationRepository moderation;
  private final Outbox outbox;
  private final Clock clock;

  ModerationService(ModerationRepository moderation, Outbox outbox, Clock clock) {
    this.moderation = moderation;
    this.outbox = outbox;
    this.clock = clock;
  }

  // ---- people ------------------------------------------------------------------------------------------------

  public void report(UUID reporterId, UUID opportunityId, String reason, String details) {
    String cleanReason = ModerationRules.reason(reason);
    String cleanDetails = ModerationRules.details(cleanReason, details);
    Target target = moderation.target(opportunityId).filter(t -> moderation.isPublic(t.opportunityId()))
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
    if (target.businessOwnerId().equals(reporterId)) {
      throw new MarketException(MarketError.WRONG_STATE, "You cannot report your own opportunity");
    }
    if (!moderation.insertReport(UUID.randomUUID(), opportunityId, reporterId, cleanReason, cleanDetails,
        clock.instant())) {
      throw new MarketException(MarketError.WRONG_STATE, "You already reported this opportunity");
    }
  }

  // ---- staff -------------------------------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public QueuePage queue(boolean openOnly, int page, int size) {
    return moderation.queue(openOnly, page, size);
  }

  @Transactional(readOnly = true)
  public Detail detail(UUID opportunityId) {
    return moderation.detail(opportunityId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
  }

  @Transactional(readOnly = true)
  public Stats stats() {
    return moderation.stats();
  }

  /** Staff decide that the reports are not a problem: the opportunity stays as it is. */
  public void dismiss(UUID staffId, UUID opportunityId, String reason) {
    String why = ModerationRules.reason(reason, "reason");
    Target target = target(opportunityId);
    if (moderation.openReports(opportunityId) == 0) {
      throw new MarketException(MarketError.WRONG_STATE, "There is no open report on this opportunity");
    }
    moderation.closeReports(opportunityId, "DISMISSED", staffId, clock.instant());
    audit(staffId, "REPORTS_DISMISSED", target, why);
  }

  public void hide(UUID staffId, UUID opportunityId, String reason) {
    change(staffId, opportunityId, reason, "HIDDEN", "VISIBLE");
  }

  public void remove(UUID staffId, UUID opportunityId, String reason) {
    change(staffId, opportunityId, reason, "REMOVED", "VISIBLE", "HIDDEN");
  }

  public void restore(UUID staffId, UUID opportunityId, String reason) {
    change(staffId, opportunityId, reason, "VISIBLE", "HIDDEN", "REMOVED");
  }

  private void change(UUID staffId, UUID opportunityId, String reason, String to, String... allowedFrom) {
    String why = ModerationRules.reason(reason, "reason");
    Target target = target(opportunityId);
    if (!List.of(allowedFrom).contains(target.moderation())) {
      throw new MarketException(MarketError.WRONG_STATE, "Cannot go from " + target.moderation() + " to " + to);
    }
    Instant now = clock.instant();
    moderation.setModeration(opportunityId, to, "VISIBLE".equals(to) ? null : why);
    if (!"VISIBLE".equals(to)) {
      moderation.closeReports(opportunityId, "ACTIONED", staffId, now);
    }
    String action = "VISIBLE".equals(to) ? "RESTORED" : to;
    // names and a reason only; the business reads the details in the app
    outbox.append(DomainEvent.OPPORTUNITY_MODERATED, Map.of("opportunityId", opportunityId.toString(),
        "opportunityTitle", target.title(), "businessUserId", target.businessOwnerId().toString(),
        "action", action, "reason", why), null);
    audit(staffId, "OPPORTUNITY_" + action, target, why);
  }

  private Target target(UUID opportunityId) {
    return moderation.target(opportunityId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
  }

  private void audit(UUID staffId, String action, Target target, String reason) {
    outbox.append(DomainEvent.AUDIT_RECORDED, Map.of("actorId", staffId.toString(), "action", action,
        "targetType", "OPPORTUNITY", "targetId", target.opportunityId().toString(), "reason", reason,
        "detail", Map.of("title", target.title())), null);
  }
}
