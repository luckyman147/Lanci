package tn.lanci.marketplace.app.chat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Storage of chat messages; knows the two people of a conversation from the application. */
public interface ChatRepository {

  /** Who may talk about an application, and whether the chat is open. */
  record Thread(UUID applicationId, UUID studentId, UUID businessOwnerId, String studentName, String businessName,
      String opportunityTitle, boolean open) {

    public boolean has(UUID user) {
      return user.equals(studentId) || user.equals(businessOwnerId);
    }

    public UUID otherThan(UUID user) {
      return user.equals(studentId) ? businessOwnerId : studentId;
    }

    public String nameOf(UUID user) {
      return user.equals(studentId) ? studentName : businessName;
    }
  }

  record Message(UUID id, UUID applicationId, UUID senderId, String body, Instant createdAt) {}

  record Summary(UUID applicationId, String opportunityTitle, String otherName, String lastBody, Instant lastAt,
      long unread) {}

  Optional<Thread> thread(UUID applicationId);

  /** Messages after the given moment (all when null), oldest first, at most {@code limit}. */
  List<Message> messages(UUID applicationId, Instant after, int limit);

  void insert(Message message);

  long sentSince(UUID senderId, Instant since);

  void markRead(UUID applicationId, UUID userId, Instant at);

  /** The open conversations of a user with the last message and the number of unread ones. */
  List<Summary> conversations(UUID userId);

  long unreadTotal(UUID userId);
}
