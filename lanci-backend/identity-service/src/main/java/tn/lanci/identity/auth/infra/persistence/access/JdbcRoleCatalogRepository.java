package tn.lanci.identity.auth.infra.persistence.access;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.identity.auth.app.port.AccessPorts.RoleCatalogRepository;
import tn.lanci.identity.auth.domain.access.permission.Permission;
import tn.lanci.identity.auth.domain.access.permission.RoleCatalog;
import tn.lanci.identity.auth.domain.role.Role;

/**
 * Loads the permission catalog. The tables are written only by a Flyway migration, so the result
 * is kept for the life of the process: a catalog change ships with a new release.
 */
@Repository
public class JdbcRoleCatalogRepository implements RoleCatalogRepository {

  private final JdbcClient jdbc;
  private volatile RoleCatalog cached;

  JdbcRoleCatalogRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public RoleCatalog load() {
    RoleCatalog catalog = cached;
    if (catalog == null) {
      catalog = read();
      cached = catalog;
    }
    return catalog;
  }

  private RoleCatalog read() {
    List<Permission> permissions = jdbc
        .sql("SELECT code, description, sensitive, sealed, own_scope FROM permissions")
        .query((rs, i) -> new Permission(rs.getString("code"), rs.getString("description"),
            rs.getBoolean("sensitive"), rs.getBoolean("sealed"), rs.getBoolean("own_scope")))
        .list();
    Map<Role, Set<String>> byRole = new EnumMap<>(Role.class);
    jdbc.sql("SELECT role, permission_code FROM role_permissions")
        .query((rs, i) -> Map.entry(Role.valueOf(rs.getString("role")), rs.getString("permission_code")))
        .list()
        .forEach(e -> byRole.computeIfAbsent(e.getKey(), r -> new HashSet<>()).add(e.getValue()));
    return new RoleCatalog(permissions, byRole);
  }
}
