package tn.lanci.identity.verification.domain.details;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

class DetailsRulesTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

  private static StudentDetails valid() {
    return new StudentDetails("Yosri Ben Salah", "01234567", LocalDate.of(2005, 3, 14), "+216 20 123 456",
        "ISTICOM Sousse", "Computer science", "2026-IT-0457", "2026/2027", LocalDate.of(2027, 9, 30));
  }

  private static List<FieldIssue> check(StudentDetails d) {
    return DetailsRules.validate(d, "Yosri", "Ben Salah", TODAY);
  }

  @Test
  void aCompleteFormHasNoProblem() {
    assertThat(check(valid())).isEmpty();
  }

  @ParameterizedTest
  @CsvSource({"1234567", "012345678", "0123456a", "''"})
  void theCinMustBeExactlyEightDigits(String cin) {
    var d = new StudentDetails("Yosri Ben Salah", cin.replace("''", ""), valid().birthDate(), valid().phone(),
        valid().school(), valid().fieldOfStudy(), valid().studentNumber(), valid().academicYear(), valid().cardExpiry());
    assertThat(check(d)).containsExactly(new FieldIssue("cin", "CIN_FORMAT"));
  }

  @Test
  void aStudentUnderSixteenIsRefusedAndExactlySixteenIsAccepted() {
    var young = withBirth(TODAY.minusYears(16).plusDays(1));
    var sixteen = withBirth(TODAY.minusYears(16));
    assertThat(check(young)).containsExactly(new FieldIssue("birthDate", "UNDER_AGE"));
    assertThat(check(sixteen)).isEmpty();
  }

  @Test
  void theAcademicYearMustBeTheCurrentOneWhateverTheSeparator() {
    assertThat(check(withYear("2025/2026"))).containsExactly(new FieldIssue("academicYear", "ACADEMIC_YEAR_NOT_CURRENT"));
    assertThat(check(withYear("2026 - 2027"))).isEmpty();
    assertThat(DetailsRules.normalizeYear("2026-2027")).isEqualTo("2026/2027");
  }

  @ParameterizedTest
  @CsvSource({"2026-08-31,2025/2026", "2026-09-01,2026/2027", "2027-01-15,2026/2027", "2027-09-01,2027/2028"})
  void theAcademicYearStartsInSeptember(LocalDate day, String expected) {
    assertThat(DetailsRules.currentAcademicYear(day)).isEqualTo(expected);
  }

  @Test
  void theCardMustExpireInTheFuture() {
    var expired = withExpiry(LocalDate.of(2026, 9, 30));
    var today = withExpiry(TODAY);
    assertThat(check(expired)).containsExactly(new FieldIssue("cardExpiry", "CARD_EXPIRED"));
    assertThat(check(today)).containsExactly(new FieldIssue("cardExpiry", "CARD_EXPIRED"));
    assertThat(check(withExpiry(TODAY.plusDays(1)))).isEmpty();
  }

  @Test
  void theNameMustMatchTheAccountIgnoringAccentsCaseAndOrder() {
    assertThat(DetailsRules.validate(withName("BEN SALAH yosri"), "Yosri", "Ben Salah", TODAY)).isEmpty();
    assertThat(DetailsRules.validate(withName("Yösri Ben Salah"), "Yosri", "Ben Salah", TODAY)).isEmpty();
    assertThat(DetailsRules.validate(withName("Karim Hamdi"), "Yosri", "Ben Salah", TODAY))
        .containsExactly(new FieldIssue("fullName", "NAME_MISMATCH"));
  }

  @Test
  void everyEmptyFieldIsReportedAsRequired() {
    var empty = new StudentDetails(" ", "01234567", null, "+21620123456", "", null, "", "2026/2027", null);
    assertThat(check(empty)).extracting(FieldIssue::field)
        .contains("fullName", "school", "fieldOfStudy", "studentNumber", "birthDate", "cardExpiry");
  }

  @Test
  void todayIsTodayInTunisiaNotInUtc() {
    // 23:30 UTC on 14 December is already 00:30 on 15 December in Tunis (UTC+1)
    assertThat(DetailsRules.today(Instant.parse("2026-12-14T23:30:00Z"))).isEqualTo(LocalDate.of(2026, 12, 15));
  }

  private static StudentDetails withBirth(LocalDate d) {
    var v = valid();
    return new StudentDetails(v.fullName(), v.cin(), d, v.phone(), v.school(), v.fieldOfStudy(), v.studentNumber(),
        v.academicYear(), v.cardExpiry());
  }

  private static StudentDetails withYear(String year) {
    var v = valid();
    return new StudentDetails(v.fullName(), v.cin(), v.birthDate(), v.phone(), v.school(), v.fieldOfStudy(),
        v.studentNumber(), year, v.cardExpiry());
  }

  private static StudentDetails withExpiry(LocalDate d) {
    var v = valid();
    return new StudentDetails(v.fullName(), v.cin(), v.birthDate(), v.phone(), v.school(), v.fieldOfStudy(),
        v.studentNumber(), v.academicYear(), d);
  }

  private static StudentDetails withName(String name) {
    var v = valid();
    return new StudentDetails(name, v.cin(), v.birthDate(), v.phone(), v.school(), v.fieldOfStudy(),
        v.studentNumber(), v.academicYear(), v.cardExpiry());
  }
}
