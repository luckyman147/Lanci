package tn.lanci.identity.auth.infra.persistence.user;

import static tn.lanci.identity.auth.infra.persistence.support.Sql.instant;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.domain.user.User;
import tn.lanci.identity.auth.domain.user.UserFactory;
import tn.lanci.identity.auth.domain.user.profile.Profile;
import tn.lanci.identity.auth.domain.user.value.EmailAddress;
import tn.lanci.identity.auth.domain.user.value.TermsConsent;
import tn.lanci.identity.auth.domain.user.value.UserStatus;

/** One query returns the whole User aggregate: user, its profile and its roles. */
final class UserRows {

  static final String SELECT =
      "SELECT u.id, u.email, u.password_hash, u.status, u.email_verified_at, u.failed_attempts,"
          + " u.locked_until, u.authz_version, u.terms_version, u.terms_accepted_at, u.created_at,"
          + " p.first_name, p.last_name, p.display_name, p.locale, p.avatar_id,"
          + " p.created_at AS profile_created_at, p.updated_at AS profile_updated_at,"
          + " array_agg(r.role) AS roles"
          + " FROM users u JOIN user_profiles p ON p.user_id = u.id"
          + " JOIN user_roles r ON r.user_id = u.id";

  static final String GROUP_BY = " GROUP BY u.id, p.user_id";

  private UserRows() {}

  static User map(ResultSet rs, int rowNum) throws SQLException {
    UUID id = rs.getObject("id", UUID.class);
    Profile profile = Profile.restore(id, rs.getString("first_name"), rs.getString("last_name"),
        rs.getString("display_name"), rs.getString("locale"), rs.getObject("avatar_id", UUID.class),
        instant(rs, "profile_created_at"),
        instant(rs, "profile_updated_at"));
    String termsVersion = rs.getString("terms_version");
    TermsConsent terms =
        termsVersion == null ? null : new TermsConsent(termsVersion, instant(rs, "terms_accepted_at"));
    return UserFactory.restore(id, new EmailAddress(rs.getString("email")), profile,
        rs.getString("password_hash"), UserStatus.valueOf(rs.getString("status")), roles(rs),
        rs.getLong("authz_version"), instant(rs, "email_verified_at"), rs.getInt("failed_attempts"),
        instant(rs, "locked_until"), terms, instant(rs, "created_at"));
  }

  private static Set<Role> roles(ResultSet rs) throws SQLException {
    Set<Role> roles = EnumSet.noneOf(Role.class);
    for (Object role : (Object[]) rs.getArray("roles").getArray()) {
      roles.add(Role.valueOf((String) role));
    }
    return roles;
  }
}
