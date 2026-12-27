package tn.lanci.identity.admin;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.identity.audit.AuditLog;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The activity log: every admin action, newest first. Read-only; the log itself is insert-only. */
@RestController
@RequestMapping("/api/v1/admin/audit")
public class AdminAuditController {

  private final AuditLog log;

  AdminAuditController(AuditLog log) {
    this.log = log;
  }

  /** {@code from} and {@code to} are days (yyyy-MM-dd, UTC), both included. */
  @GetMapping
  @RequiresPermission(Permissions.AUDIT_READ)
  public AuditLog.Page search(@RequestParam(required = false) String action,
      @RequestParam(required = false) UUID actor, @RequestParam(required = false) String target,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
    Instant start = from == null ? null : from.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant end = to == null ? null : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    return log.search(new AuditLog.Query(action, actor, target, start, end, Math.max(page, 0),
        Math.min(Math.max(size, 1), 100)));
  }
}
