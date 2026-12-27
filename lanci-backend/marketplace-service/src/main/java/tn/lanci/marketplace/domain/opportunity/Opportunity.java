package tn.lanci.marketplace.domain.opportunity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;
import tn.lanci.marketplace.domain.opportunity.status.OpportunityStatus;

/** A job a business posts (O-01, O-02). The business that owns it is the only one who can change it. */
public final class Opportunity {

  /** What a business types. {@code budgetMin} and {@code budgetMax} are in TND and optional. */
  public record Content(String title, String description, OpportunityType type, WorkMode mode, String city,
      Integer budgetMin, Integer budgetMax, LocalDate deadline) {}

  private final UUID id;
  private final UUID companyId;
  private Content content;
  private OpportunityStatus status;

  public Opportunity(UUID id, UUID companyId, Content content, OpportunityStatus status) {
    this.id = id;
    this.companyId = companyId;
    this.content = content;
    this.status = status;
  }

  public static Opportunity post(UUID companyId, Content content, LocalDate today) {
    return new Opportunity(UUID.randomUUID(), companyId, checked(content, today), OpportunityStatus.ACTIVE);
  }

  public UUID id() { return id; }
  public UUID companyId() { return companyId; }
  public Content content() { return content; }
  public OpportunityStatus status() { return status; }

  public void edit(Content changes, LocalDate today) {
    requireNot(OpportunityStatus.CLOSED, OpportunityStatus.DELETED);
    this.content = checked(changes, today);
  }

  public void pause() {
    requireNot(OpportunityStatus.PAUSED, OpportunityStatus.CLOSED, OpportunityStatus.DELETED);
    this.status = OpportunityStatus.PAUSED;
  }

  public void resume() {
    if (status != OpportunityStatus.PAUSED) {
      throw new MarketException(MarketError.WRONG_STATE, "Only a paused opportunity can be resumed");
    }
    this.status = OpportunityStatus.ACTIVE;
  }

  public void close() {
    requireNot(OpportunityStatus.CLOSED, OpportunityStatus.DELETED);
    this.status = OpportunityStatus.CLOSED;
  }

  public void delete() {
    requireNot(OpportunityStatus.DELETED);
    this.status = OpportunityStatus.DELETED;
  }

  /** Students can apply while it is active and the deadline has not passed. */
  public boolean acceptsApplications(LocalDate today) {
    return status == OpportunityStatus.ACTIVE && !content.deadline().isBefore(today);
  }

  private void requireNot(OpportunityStatus... forbidden) {
    for (OpportunityStatus s : forbidden) {
      if (status == s) {
        throw new MarketException(MarketError.WRONG_STATE, "This opportunity is " + status);
      }
    }
  }

  private static Content checked(Content c, LocalDate today) {
    List<FieldIssue> issues = new ArrayList<>();
    text(issues, "title", c.title(), 120);
    text(issues, "description", c.description(), 4000);
    text(issues, "city", c.city(), 80);
    if (c.type() == null) issues.add(new FieldIssue("type", "REQUIRED"));
    if (c.mode() == null) issues.add(new FieldIssue("mode", "REQUIRED"));
    if (c.deadline() == null) {
      issues.add(new FieldIssue("deadline", "REQUIRED"));
    } else if (c.deadline().isBefore(today)) {
      issues.add(new FieldIssue("deadline", "DEADLINE_IN_PAST"));
    }
    if ((c.budgetMin() != null && c.budgetMin() < 0) || (c.budgetMax() != null && c.budgetMax() < 0)) {
      issues.add(new FieldIssue("budgetMin", "BUDGET_NEGATIVE"));
    } else if (c.budgetMin() != null && c.budgetMax() != null && c.budgetMin() > c.budgetMax()) {
      issues.add(new FieldIssue("budgetMax", "BUDGET_RANGE"));
    }
    if (!issues.isEmpty()) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    return new Content(c.title().trim(), c.description().trim(), c.type(), c.mode(), c.city().trim(),
        c.budgetMin(), c.budgetMax(), c.deadline());
  }

  private static void text(List<FieldIssue> issues, String field, String value, int max) {
    if (value == null || value.isBlank()) {
      issues.add(new FieldIssue(field, "REQUIRED"));
    } else if (value.trim().length() > max) {
      issues.add(new FieldIssue(field, "TOO_LONG"));
    }
  }
}
