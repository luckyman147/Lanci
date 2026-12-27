package tn.lanci.identity.admin.settings;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.platform.error.ApiProblemException;

/**
 * Lists the forms offer (schools, fields of study). A value is switched off rather than deleted so records that
 * used it stay readable. The forms still accept free text, so a missing school never blocks a student.
 */
@Service
@Transactional
public class ManagedLists {

  public static final Set<String> NAMES = Set.of("schools", "fields");

  public record Item(UUID id, String value, boolean active, int sortOrder) {}

  private final JdbcClient jdbc;
  private final AuditLog audit;
  private final Clock clock;

  ManagedLists(JdbcClient jdbc, AuditLog audit, Clock clock) {
    this.jdbc = jdbc;
    this.audit = audit;
    this.clock = clock;
  }

  /** What a form shows: active values in order. */
  @Transactional(readOnly = true)
  public List<String> active(String list) {
    return items(list, false).stream().map(Item::value).toList();
  }

  @Transactional(readOnly = true)
  public List<Item> items(String list, boolean includeInactive) {
    checkName(list);
    return jdbc.sql("SELECT id, value, active, sort_order FROM list_items WHERE list_name = :l"
            + (includeInactive ? "" : " AND active") + " ORDER BY sort_order, lower(value)")
        .param("l", list)
        .query((rs, i) -> new Item(rs.getObject("id", UUID.class), rs.getString("value"), rs.getBoolean("active"),
            rs.getInt("sort_order")))
        .list();
  }

  public Item add(UUID actorId, String list, String rawValue) {
    checkName(list);
    String value = clean(rawValue);
    UUID id = UUID.randomUUID();
    try {
      jdbc.sql("INSERT INTO list_items (id, list_name, value, active, sort_order, created_at)"
              + " VALUES (:id, :l, :v, true, (SELECT coalesce(max(sort_order), 0) + 1 FROM list_items WHERE list_name = :l), :at)")
          .param("id", id).param("l", list).param("v", value).param("at", Timestamp.from(clock.instant())).update();
    } catch (DuplicateKeyException e) {
      throw new ApiProblemException(409, "ALREADY_EXISTS", "This value is already in the list", null);
    }
    audit.record(actorId, "LIST_ITEM_ADDED", "LIST", list, null, Map.of("value", value));
    return items(list, true).stream().filter(i -> i.id().equals(id)).findFirst().orElseThrow();
  }

  /** Renames and/or switches a value on or off. */
  public Item update(UUID actorId, String list, UUID id, String newValue, Boolean active) {
    checkName(list);
    Item before = items(list, true).stream().filter(i -> i.id().equals(id)).findFirst()
        .orElseThrow(() -> new ApiProblemException(404, "NOT_FOUND", "Unknown list value", null));
    String value = newValue == null ? before.value() : clean(newValue);
    boolean on = active == null ? before.active() : active;
    try {
      jdbc.sql("UPDATE list_items SET value = :v, active = :a WHERE id = :id").param("v", value).param("a", on)
          .param("id", id).update();
    } catch (DuplicateKeyException e) {
      throw new ApiProblemException(409, "ALREADY_EXISTS", "This value is already in the list", null);
    }
    audit.record(actorId, "LIST_ITEM_UPDATED", "LIST", list, null,
        Map.of("from", before.value(), "to", value, "active", on));
    return new Item(id, value, on, before.sortOrder());
  }

  private static void checkName(String list) {
    if (!NAMES.contains(list)) {
      throw new ApiProblemException(404, "NOT_FOUND", "Unknown list", null);
    }
  }

  private static String clean(String raw) {
    String value = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
    if (value.length() < 2 || value.length() > 80) {
      throw new ApiProblemException(422, "INVALID_VALUE", "A value has 2 to 80 characters", null);
    }
    return value;
  }
}
