package tn.lanci.marketplace.domain.application;

import java.util.List;
import java.util.UUID;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** A verified student's application to one opportunity (P-01). One per student and opportunity. */
public final class Application {

  public static final int MAX_MESSAGE = 1000;
  public static final int MIN_MESSAGE = 10;

  /** The student as they were when they applied. */
  public record Applicant(UUID studentId, String name, String school, String fieldOfStudy) {}

  private final UUID id;
  private final UUID opportunityId;
  private final Applicant applicant;
  private final String message;
  private ApplicationStatus status;

  public Application(UUID id, UUID opportunityId, Applicant applicant, String message, ApplicationStatus status) {
    this.id = id;
    this.opportunityId = opportunityId;
    this.applicant = applicant;
    this.message = message;
    this.status = status;
  }

  public static Application send(UUID opportunityId, Applicant applicant, String message) {
    String text = message == null ? "" : message.trim();
    if (text.length() < MIN_MESSAGE || text.length() > MAX_MESSAGE) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "The message has the wrong length",
          List.of(new FieldIssue("message", text.length() < MIN_MESSAGE ? "MESSAGE_TOO_SHORT" : "TOO_LONG")));
    }
    return new Application(UUID.randomUUID(), opportunityId, applicant, text, ApplicationStatus.SENT);
  }

  public UUID id() { return id; }
  public UUID opportunityId() { return opportunityId; }
  public Applicant applicant() { return applicant; }
  public String message() { return message; }
  public ApplicationStatus status() { return status; }

  /** The business answers. Only the moves in {@link ApplicationStatus#next()} are allowed. */
  public void answer(ApplicationStatus answer) {
    if (!status.next().contains(answer)) {
      throw new MarketException(MarketError.WRONG_STATE, "Cannot go from " + status + " to " + answer);
    }
    this.status = answer;
  }
}
