package tn.lanci.platform.outbox;

import java.util.Map;
import java.util.UUID;

/** Writes a message in the same database transaction as the data change. */
public interface Outbox {

  /**
   * @param data identifiers and minimal fields only (never documents, CIN, passwords)
   * @param secrets values needed only for delivery (for example a raw token); scrubbed once sent
   */
  UUID append(String type, Map<String, Object> data, Map<String, Object> secrets);
}
