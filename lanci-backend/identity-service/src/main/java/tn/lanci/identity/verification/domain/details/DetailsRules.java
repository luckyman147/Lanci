package tn.lanci.identity.verification.domain.details;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

/** The checks on the form that need no database: each problem is attached to its field (W04). */
public final class DetailsRules {

  public static final int MINIMUM_AGE = 16;
  private static final Pattern CIN = Pattern.compile("\\d{8}");
  private static final Pattern PHONE = Pattern.compile("\\+?[0-9 ]{8,16}");
  private static final Pattern YEAR = Pattern.compile("(\\d{4})\\s*[/-]\\s*(\\d{4})");

  private static final java.time.ZoneId TUNIS = java.time.ZoneId.of("Africa/Tunis");

  private DetailsRules() {}

  /** "Today" for dates on a card is today in Tunisia, whatever the server clock zone is. */
  public static LocalDate today(java.time.Instant now) {
    return LocalDate.ofInstant(now, TUNIS);
  }

  /** The academic year that starts in September: 2026/2027 from September 2026 to August 2027. */
  public static String currentAcademicYear(LocalDate today) {
    int start = today.getMonthValue() >= 9 ? today.getYear() : today.getYear() - 1;
    return start + "/" + (start + 1);
  }

  /** "2026-2027" and "2026 / 2027" are both accepted and stored as "2026/2027". */
  public static String normalizeYear(String raw) {
    var m = YEAR.matcher(raw == null ? "" : raw.trim());
    return m.matches() ? m.group(1) + "/" + m.group(2) : raw;
  }

  public static List<FieldIssue> validate(
      StudentDetails d, String accountFirstName, String accountLastName, LocalDate today) {
    List<FieldIssue> issues = new ArrayList<>();
    required(issues, "fullName", d.fullName());
    required(issues, "school", d.school());
    required(issues, "fieldOfStudy", d.fieldOfStudy());
    required(issues, "studentNumber", d.studentNumber());
    if (d.fullName() != null && !d.fullName().isBlank()
        && !NameMatcher.matches(d.fullName(), accountFirstName, accountLastName)) {
      issues.add(new FieldIssue("fullName", "NAME_MISMATCH"));
    }
    if (d.cin() == null || !CIN.matcher(d.cin()).matches()) {
      issues.add(new FieldIssue("cin", "CIN_FORMAT"));
    }
    if (d.phone() == null || !PHONE.matcher(d.phone()).matches()) {
      issues.add(new FieldIssue("phone", "PHONE_FORMAT"));
    }
    if (d.birthDate() == null) {
      issues.add(new FieldIssue("birthDate", "REQUIRED"));
    } else if (d.birthDate().plusYears(MINIMUM_AGE).isAfter(today)) {
      issues.add(new FieldIssue("birthDate", "UNDER_AGE"));
    }
    if (!currentAcademicYear(today).equals(normalizeYear(d.academicYear()))) {
      issues.add(new FieldIssue("academicYear", "ACADEMIC_YEAR_NOT_CURRENT"));
    }
    if (d.cardExpiry() == null) {
      issues.add(new FieldIssue("cardExpiry", "REQUIRED"));
    } else if (!d.cardExpiry().isAfter(today)) {
      issues.add(new FieldIssue("cardExpiry", "CARD_EXPIRED"));
    }
    return issues;
  }

  private static void required(List<FieldIssue> issues, String field, String value) {
    if (value == null || value.isBlank()) {
      issues.add(new FieldIssue(field, "REQUIRED"));
    }
  }
}
