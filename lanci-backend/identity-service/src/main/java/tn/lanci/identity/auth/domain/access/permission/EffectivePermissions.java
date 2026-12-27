package tn.lanci.identity.auth.domain.access.permission;

import java.util.Set;
import java.util.TreeSet;

/** What a user may do right now: role permissions + active GRANTs - active DENYs. */
public record EffectivePermissions(Set<String> codes) {

  public static final EffectivePermissions NONE = new EffectivePermissions(Set.of());

  public EffectivePermissions {
    codes = Set.copyOf(codes);
  }

  public boolean has(String code) {
    return codes.contains(code);
  }

  /** Sorted, for stable tokens and tests. */
  public java.util.List<String> sorted() {
    return new java.util.ArrayList<>(new TreeSet<>(codes));
  }
}
