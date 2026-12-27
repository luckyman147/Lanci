package tn.lanci.identity.auth.app.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.identity.auth.domain.access.audit.AuthzAuditEvent;
import tn.lanci.identity.auth.domain.access.override.PermissionOverride;
import tn.lanci.identity.auth.domain.access.permission.RoleCatalog;

public final class AccessPorts {

  private AccessPorts() {}

  public interface RoleCatalogRepository {
    /** Loads the read-only catalog (cached by the implementation; the tables change only by migration). */
    RoleCatalog load();
  }

  public interface OverrideRepository {
    List<PermissionOverride> findByUser(UUID userId);

    Optional<PermissionOverride> findById(UUID id);

    void save(PermissionOverride override);
  }

  public interface AuthzAuditRepository {
    void append(AuthzAuditEvent event);

    List<AuthzAuditEvent> findByTarget(UUID targetUserId, Instant since);
  }
}
