package tn.lanci.identity.verification.domain.details;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Compares the name typed in the form with the account name, ignoring accents, case and word order. */
public final class NameMatcher {

  private NameMatcher() {}

  public static boolean matches(String typed, String firstName, String lastName) {
    return words(typed).equals(words(firstName + " " + lastName));
  }

  static Set<String> words(String value) {
    String plain = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "").toLowerCase();
    return Arrays.stream(plain.split("[^\\p{L}]+")).filter(w -> !w.isEmpty())
        .collect(Collectors.toCollection(TreeSet::new));
  }
}
