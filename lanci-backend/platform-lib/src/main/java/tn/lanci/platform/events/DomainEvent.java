package tn.lanci.platform.events;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A business fact one service announces on the event exchange (for example application.received).
 * It carries identifiers and the minimum text a reader needs, never documents, passwords or tokens.
 * Readers ask the owning service for anything more.
 */
public record DomainEvent(UUID id, String type, Instant occurredAt, String traceId, Map<String, Object> data) {

  /** Topic exchange for business events; the routing key is the event type. */
  public static final String EXCHANGE = "lanci.events";

  public static final String APPLICATION_RECEIVED = "application.received";

  /** Queue notification-service reads for APPLICATION_RECEIVED; failures end in the failed queue. */
  public static final String APPLICATION_RECEIVED_QUEUE = "lanci.notification.application-received";

  /** The business accepted a candidate: the chat between them is now open. */
  public static final String APPLICATION_ACCEPTED = "application.accepted";

  public static final String APPLICATION_ACCEPTED_QUEUE = "lanci.notification.application-accepted";

  /** Someone wrote in a chat. Carries who and where, never the text. */
  public static final String CHAT_MESSAGE = "chat.message";

  public static final String CHAT_MESSAGE_QUEUE = "lanci.notification.chat-message";

  /** The student delivered the work; the business is asked to confirm. */
  public static final String JOB_DELIVERED = "job.delivered";

  public static final String JOB_DELIVERED_QUEUE = "lanci.notification.job-delivered";

  /** The business sent the work back with a note. */
  public static final String JOB_CHANGES_REQUESTED = "job.changes-requested";

  public static final String JOB_CHANGES_REQUESTED_QUEUE = "lanci.notification.job-changes-requested";

  /** The business confirmed the work; both sides may now review. */
  public static final String JOB_COMPLETED = "job.completed";

  public static final String JOB_COMPLETED_QUEUE = "lanci.notification.job-completed";

  /** An account was suspended or reactivated by staff; the marketplace hides or restores a business's opportunities. */
  public static final String USER_SUSPENDED = "user.suspended";

  public static final String USER_REACTIVATED = "user.reactivated";

  public static final String USER_STATUS_QUEUE = "lanci.marketplace.user-status";

  /** Another service tells identity about an admin action so it shows in the one activity log. */
  public static final String AUDIT_RECORDED = "audit.recorded";

  public static final String AUDIT_QUEUE = "lanci.identity.audit";

  /** Staff hid, removed or restored an opportunity; the business is told. */
  public static final String OPPORTUNITY_MODERATED = "opportunity.moderated";

  public static final String OPPORTUNITY_MODERATED_QUEUE = "lanci.notification.opportunity-moderated";

  /**
   * The bell of the web app reads the same business events as the emails, from queues of its own (a topic exchange
   * gives each queue a copy). The queue of an event is this prefix plus its routing key.
   */
  public static final String INBOX_QUEUE_PREFIX = "lanci.identity.inbox.";

  public static final String[] INBOX_KEYS = {APPLICATION_RECEIVED, APPLICATION_ACCEPTED, CHAT_MESSAGE, JOB_DELIVERED,
      JOB_CHANGES_REQUESTED, JOB_COMPLETED, OPPORTUNITY_MODERATED};

  public static final String[] INBOX_QUEUES = java.util.Arrays.stream(INBOX_KEYS)
      .map(key -> INBOX_QUEUE_PREFIX + key).toArray(String[]::new);

  /** A reviewer decided on a company: marketplace makes the owner verified (or not). */
  public static final String COMPANY_VERIFICATION_DECIDED = "company.verification-decided";

  public static final String COMPANY_VERIFICATION_QUEUE = "lanci.marketplace.company-verification";

  public static final String DEAD_EXCHANGE = "lanci.events.dead";

  public static final String DEAD_QUEUE = "lanci.events.failed";
}
