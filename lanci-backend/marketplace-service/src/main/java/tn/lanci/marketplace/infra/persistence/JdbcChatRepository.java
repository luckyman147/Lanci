package tn.lanci.marketplace.infra.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.chat.ChatRepository;

@Repository
public class JdbcChatRepository implements ChatRepository {

  private static final String THREAD = """
      SELECT a.id, a.student_id, c.owner_id, a.student_name, c.name AS business_name, o.title, a.status
        FROM applications a
        JOIN opportunities o ON o.id = a.opportunity_id
        JOIN companies c ON c.id = o.company_id
       WHERE a.id = :id""";

  /**
   * The applications whose chat a person can open: the ones they made (students) or the ones to their company
   * (business). Two branches that each start from an index, instead of one {@code OR} that made the database read
   * every accepted application of the platform.
   */
  private static final String MY_CHATS = """
      SELECT a1.id FROM applications a1
       WHERE a1.student_id = :u AND a1.status IN ('ACCEPTED', 'DELIVERED', 'COMPLETED')
      UNION
      SELECT a2.id FROM companies c2
        JOIN opportunities o2 ON o2.company_id = c2.id
        JOIN applications a2 ON a2.opportunity_id = o2.id
       WHERE c2.owner_id = :u AND a2.status IN ('ACCEPTED', 'DELIVERED', 'COMPLETED')""";

  /** Open conversations of a user, with unread = messages from the other side after the user's last read. */
  private static final String CONVERSATIONS = """
      SELECT * FROM (
      SELECT a.id, o.title,
             CASE WHEN a.student_id = :u THEN c.name ELSE a.student_name END AS other_name,
             lm.body AS last_body, lm.created_at AS last_at,
             (SELECT count(*) FROM chat_messages m
               WHERE m.application_id = a.id AND m.sender_id <> :u
                 AND m.created_at > COALESCE((SELECT r.last_read_at FROM chat_reads r
                                               WHERE r.application_id = a.id AND r.user_id = :u), 'epoch'::timestamptz)) AS unread,
             a.updated_at
        FROM applications a
        JOIN opportunities o ON o.id = a.opportunity_id
        JOIN companies c ON c.id = o.company_id
        LEFT JOIN LATERAL (SELECT m.body, m.created_at FROM chat_messages m
                            WHERE m.application_id = a.id ORDER BY m.created_at DESC LIMIT 1) lm ON true
       WHERE a.id IN (""" + MY_CHATS + """
      )
      ) t ORDER BY COALESCE(t.last_at, t.updated_at) DESC""";

  /** The number behind the badge in the header (asked every 30 seconds by every open page): counts only. */
  private static final String UNREAD = """
      SELECT count(*) FROM chat_messages m
       WHERE m.application_id IN (""" + MY_CHATS + """
      )
         AND m.sender_id <> :u
         AND m.created_at > COALESCE((SELECT r.last_read_at FROM chat_reads r
                                       WHERE r.application_id = m.application_id AND r.user_id = :u), 'epoch'::timestamptz)""";

  private final JdbcClient jdbc;

  JdbcChatRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Thread> thread(UUID applicationId) {
    return jdbc.sql(THREAD).param("id", applicationId)
        .query((rs, i) -> new Thread(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
            rs.getObject("owner_id", UUID.class), rs.getString("student_name"), rs.getString("business_name"),
            rs.getString("title"), tn.lanci.marketplace.domain.application.ApplicationStatus
                .valueOf(rs.getString("status")).chatOpen()))
        .optional();
  }

  @Override
  public List<Message> messages(UUID applicationId, Instant after, int limit) {
    return jdbc.sql("""
            SELECT id, application_id, sender_id, body, created_at FROM chat_messages
             WHERE application_id = :a AND (CAST(:after AS timestamptz) IS NULL OR created_at > CAST(:after AS timestamptz))
             ORDER BY created_at, id LIMIT :limit""")
        .param("a", applicationId).param("after", after == null ? null : Timestamp.from(after))
        .param("limit", limit)
        .query((rs, i) -> new Message(rs.getObject("id", UUID.class), rs.getObject("application_id", UUID.class),
            rs.getObject("sender_id", UUID.class), rs.getString("body"), rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public void insert(Message m) {
    jdbc.sql("INSERT INTO chat_messages (id, application_id, sender_id, body, created_at) VALUES (:id, :a, :s, :b, :at)")
        .param("id", m.id()).param("a", m.applicationId()).param("s", m.senderId()).param("b", m.body())
        .param("at", Timestamp.from(m.createdAt())).update();
  }

  @Override
  public long sentSince(UUID senderId, Instant since) {
    return jdbc.sql("SELECT count(*) FROM chat_messages WHERE sender_id = :s AND created_at > :since")
        .param("s", senderId).param("since", Timestamp.from(since)).query(Long.class).single();
  }

  @Override
  public void markRead(UUID applicationId, UUID userId, Instant at) {
    jdbc.sql("""
            INSERT INTO chat_reads (application_id, user_id, last_read_at) VALUES (:a, :u, :at)
            ON CONFLICT (application_id, user_id) DO UPDATE SET last_read_at = GREATEST(chat_reads.last_read_at, EXCLUDED.last_read_at)""")
        .param("a", applicationId).param("u", userId).param("at", Timestamp.from(at)).update();
  }

  @Override
  public List<Summary> conversations(UUID userId) {
    return jdbc.sql(CONVERSATIONS).param("u", userId)
        .query((rs, i) -> new Summary(rs.getObject("id", UUID.class), rs.getString("title"),
            rs.getString("other_name"), rs.getString("last_body"),
            rs.getTimestamp("last_at") == null ? null : rs.getTimestamp("last_at").toInstant(), rs.getLong("unread")))
        .list();
  }

  @Override
  public long unreadTotal(UUID userId) {
    return jdbc.sql(UNREAD).param("u", userId).query(Long.class).single();
  }
}
