package tn.lanci.identity.verification.domain.details;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tn.lanci.identity.verification.domain.document.DocumentKind;

/**
 * What the text read from a card photo tells us (OCR is imperfect, so this is a hint for the student and the
 * reviewer, not a decision):
 * <ul>
 *   <li>does it look like the right kind of card, from a few words printed on every such card;
 *   <li>is the student's name on it (every word of the name typed in the form);
 *   <li>for the national ID card, is the CIN number on it (an 8-digit number whose keyed hash equals the one saved
 *       from the form, so the number itself is never compared in clear or stored here).
 * </ul>
 * Pure logic: no storage, no network, and nothing it reads is kept.
 */
public final class CardCheck {

  /** The result of reading one card. {@code nameFound} and {@code cinFound} are null when not applicable. */
  public record Reading(boolean looksLikeCard, boolean nameFound, Boolean cinFound) {}

  /** Words printed on a Tunisian national ID card (French and Arabic), after accents are removed. */
  private static final Set<String> ID_CARD_WORDS = Set.of(
      "republique", "tunisienne", "carte", "identite", "nationale", "tunisia", "identity",
      "الجمهورية", "التونسية", "بطاقة", "التعريف", "الوطنية");

  /** Words common on a student card; the school name of the form counts as one more. */
  private static final Set<String> STUDENT_CARD_WORDS = Set.of(
      "etudiant", "etudiante", "student", "carte", "universite", "universitaire", "institut", "faculte", "ecole",
      "annee", "academic", "طالب", "طالبة", "بطاقة", "جامعة", "جامعي", "المعهد", "كلية");

  private static final Pattern EIGHT_DIGITS = Pattern.compile("(?<!\\d)\\d{8}(?!\\d)");

  private CardCheck() {}

  /**
   * @param cinMatches says whether an 8-digit candidate is the CIN saved in the form (compared by keyed hash)
   */
  public static Reading read(DocumentKind kind, List<String> lines, String fullName, String school,
      Predicate<String> cinMatches) {
    String text = fold(String.join(" ", lines));
    Set<String> words = NameMatcher.words(text);
    boolean nameFound = nameFound(fullName, words);
    return switch (kind) {
      case CIN_FRONT -> new Reading(count(ID_CARD_WORDS, text) >= 2 || (count(ID_CARD_WORDS, text) >= 1 && nameFound),
          nameFound, cinFound(text, cinMatches));
      case STUDENT_CARD -> {
        int cues = count(STUDENT_CARD_WORDS, text);
        boolean schoolFound = school != null && !school.isBlank() && containsAllWords(school, words);
        yield new Reading(cues >= 2 || (cues >= 1 && (schoolFound || nameFound)), nameFound, null);
      }
      default -> new Reading(true, nameFound, null); // the back of the card is not read
    };
  }

  private static boolean nameFound(String fullName, Set<String> textWords) {
    return fullName != null && !fullName.isBlank() && containsAllWords(fullName, textWords);
  }

  private static boolean containsAllWords(String phrase, Set<String> textWords) {
    Set<String> wanted = NameMatcher.words(phrase);
    wanted.removeIf(w -> w.length() < 2);
    return !wanted.isEmpty() && textWords.containsAll(wanted);
  }

  /** A CIN on a card can be printed with spaces ("0123 4567"), so digits split by single spaces are joined first. */
  private static boolean cinFound(String text, Predicate<String> cinMatches) {
    String joined = text.replaceAll("(?<=\\d) (?=\\d)", "");
    Matcher m = EIGHT_DIGITS.matcher(joined);
    while (m.find()) {
      if (cinMatches.test(m.group())) {
        return true;
      }
    }
    return false;
  }

  private static int count(Set<String> cues, String text) {
    int n = 0;
    for (String cue : cues) {
      if (text.contains(cue)) {
        n++;
      }
    }
    return n;
  }

  /** Lower case with accents removed, so "République" and "REPUBLIQUE" are the same. Arabic letters are kept. */
  private static String fold(String value) {
    return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
  }
}
