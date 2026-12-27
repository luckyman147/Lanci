package tn.lanci.identity.verification.it.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CARD;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.verification.it.support.VerificationTestBase;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.support.TestImages;

/** W04 and W05: the student fills the form, accepts the notice, uploads and submits. */
class StudentFlowIT extends VerificationTestBase {

  @Autowired Cases cases;

  @Test
  void aStudentWhoHasNotStartedSeesNotStarted() throws Exception {
    var s = cases.student();
    cases.status(s).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOT_STARTED"))
        .andExpect(jsonPath("$.currentPrivacyVersion").value("1.0"));
  }

  @Test
  void everyProblemOfTheFormIsReportedNextToItsField() throws Exception {
    var s = cases.student();
    var body = cases.validDetails(s);
    body.put("cin", "123");
    body.put("fullName", "Somebody Else");
    body.put("academicYear", "2020/2021");
    body.put("cardExpiry", "2020-01-01");

    cases.saveDetails(s, body).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.errors[?(@.field=='cin')].code").value("CIN_FORMAT"))
        .andExpect(jsonPath("$.errors[?(@.field=='fullName')].code").value("NAME_MISMATCH"))
        .andExpect(jsonPath("$.errors[?(@.field=='academicYear')].code").value("ACADEMIC_YEAR_NOT_CURRENT"))
        .andExpect(jsonPath("$.errors[?(@.field=='cardExpiry')].code").value("CARD_EXPIRED"));
    cases.status(s).andExpect(jsonPath("$.status").value("NOT_STARTED"));
  }

  @Test
  void validDetailsAreSavedAsADraftAndTheCinIsNeverStoredInClear() throws Exception {
    var s = cases.student();
    var body = cases.validDetails(s);

    cases.saveDetails(s, body).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DRAFT"));

    cases.status(s).andExpect(jsonPath("$.details.cin").value(body.get("cin")))
        .andExpect(jsonPath("$.details.school").value("ISTICOM Sousse"));
    var row = jdbc.queryForMap("SELECT cin_encrypted, cin_hash, cin_last_digits FROM verification_cases"
        + " WHERE student_id = ?", s.id());
    assertThat(row.values().toString()).doesNotContain((String) body.get("cin"));
    assertThat(row.get("cin_last_digits")).isEqualTo(((String) body.get("cin")).substring(4));
    assertThat((String) row.get("cin_hash")).hasSize(64);
  }

  @Test
  void documentsNeedTheConsentFirstAndTheCurrentNotice() throws Exception {
    var s = cases.student();
    cases.saveDetails(s, cases.validDetails(s));

    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 1)).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));
    cases.consent(s, "0.1").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));
    cases.consent(s, "1.0").andExpect(status().isOk()).andExpect(jsonPath("$.consent.version").value("1.0"));
    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 1)).andExpect(status().isOk());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM review_events WHERE action = 'CONSENT_ACCEPTED'"
        + " AND actor_id = ?", Integer.class, s.id())).isEqualTo(1);
  }

  @Test
  void submittingAnIncompleteCaseListsEveryMissingPiece() throws Exception {
    var s = cases.student();
    cases.saveDetails(s, cases.validDetails(s));
    cases.consent(s, "1.0");
    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 1));

    cases.submit(s).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='CIN_FRONT')].code").value("MISSING_DOCUMENT"))
        .andExpect(jsonPath("$.errors[?(@.field=='CIN_BACK')].code").value("MISSING_DOCUMENT"));
    cases.status(s).andExpect(jsonPath("$.status").value("DRAFT"));
  }

  @Test
  void aCompleteCaseIsAcceptedForReviewAndThenLocked() throws Exception {
    var s = cases.readyToSubmit();

    cases.submit(s).andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("PENDING"));

    cases.saveDetails(s, cases.validDetails(s)).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("WRONG_STATE"));
    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 5)).andExpect(status().isConflict());
    cases.submit(s).andExpect(status().isConflict());
  }

  @Test
  void theSameCinCannotBeSentFromTwoAccounts() throws Exception {
    var first = cases.submitted();
    String cin = sessions.json(cases.status(first)).get("details").get("cin").asText();
    var second = cases.student();
    var body = cases.validDetails(second);
    body.put("cin", cin);

    cases.saveDetails(second, body).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='cin')].code").value("CIN_ALREADY_USED"));
  }
}
