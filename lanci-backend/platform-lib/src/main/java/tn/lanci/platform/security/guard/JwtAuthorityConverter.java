package tn.lanci.platform.security.guard;

import java.util.ArrayList;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** roles[] become ROLE_X authorities, perms[] become plain authorities (hasAuthority('user:read')). */
public class JwtAuthorityConverter implements Converter<Jwt, AbstractAuthenticationToken> {

  @Override
  public AbstractAuthenticationToken convert(Jwt jwt) {
    List<GrantedAuthority> authorities = new ArrayList<>();
    for (String role : claimList(jwt, "roles")) {
      authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
    }
    for (String perm : claimList(jwt, "perms")) {
      authorities.add(new SimpleGrantedAuthority(perm));
    }
    return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
  }

  static List<String> claimList(Jwt jwt, String name) {
    List<String> values = jwt.getClaimAsStringList(name);
    return values == null ? List.of() : values;
  }
}
