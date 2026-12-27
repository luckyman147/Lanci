package tn.lanci.marketplace.app.chat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.chat.ChatRepository.Message;
import tn.lanci.marketplace.app.chat.ChatRepository.Summary;
import tn.lanci.marketplace.app.chat.ChatRepository.Thread;
import tn.lanci.marketplace.app.settings.PlatformSettings;
import tn.lanci.marketplace.domain.chat.ChatRules;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.outbox.Outbox;

/**
 * Chat between the student and the business owner of an accepted application. Anyone else gets "not found"
 * (the existence of a conversation is not revealed); before the acceptance nobody can write.
 */
@Service
@Transactional
public class ChatService {

  private static final int PAGE = 200;

  private final ChatRepository chats;
  private final Outbox outbox;
  private final PlatformSettings settings;
  private final Clock clock;

  ChatService(ChatRepository chats, Outbox outbox, PlatformSettings settings, Clock clock) {
    this.chats = chats;
    this.settings = settings;
    this.outbox = outbox;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<Message> messages(UUID user, UUID applicationId, Instant after) {
    participant(user, applicationId);
    return chats.messages(applicationId, after, PAGE);
  }

  public Message send(UUID user, UUID applicationId, String body) {
    Thread thread = participant(user, applicationId);
    if (!thread.open()) {
      throw new MarketException(MarketError.WRONG_STATE, "The chat opens when the application is accepted");
    }
    String text = ChatRules.clean(body);
    Instant now = clock.instant();
    if (chats.sentSince(user, now.minus(Duration.ofMinutes(1))) >= settings.chatMaxPerMinute()) {
      throw new MarketException(MarketError.TOO_MANY_MESSAGES, "Too many messages, wait a moment");
    }
    Message message = new Message(UUID.randomUUID(), applicationId, user, text, now);
    chats.insert(message);
    chats.markRead(applicationId, user, now);
    // same transaction: the other side is told about every message that exists. The text is not in the event.
    outbox.append(DomainEvent.CHAT_MESSAGE, Map.of("applicationId", applicationId.toString(),
        "recipientUserId", thread.otherThan(user).toString(), "senderName", thread.nameOf(user),
        "opportunityTitle", thread.opportunityTitle()), null);
    return message;
  }

  public void markRead(UUID user, UUID applicationId) {
    participant(user, applicationId);
    chats.markRead(applicationId, user, clock.instant());
  }

  @Transactional(readOnly = true)
  public List<Summary> conversations(UUID user) {
    return chats.conversations(user);
  }

  @Transactional(readOnly = true)
  public long unread(UUID user) {
    return chats.unreadTotal(user);
  }

  private Thread participant(UUID user, UUID applicationId) {
    return chats.thread(applicationId).filter(t -> t.has(user))
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Conversation not found"));
  }
}
