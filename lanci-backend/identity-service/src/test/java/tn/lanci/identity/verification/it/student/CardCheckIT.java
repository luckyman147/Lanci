package tn.lanci.identity.verification.it.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CARD;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CIN_BACK;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CIN_FRONT;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrReader;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrText;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.it.support.VerificationTestBase;
import tn.lanci.identity.verification.support.TestImages;

/** The text read from a card photo: wrong pictures are refused, mismatches are noted for the reviewer. */
class CardCheckIT extends VerificationTestBase {

  @Autowired Cases cases;
  @MockBean OcrReader ocr;

  @BeforeEach
  void quiet() {
    reset(ocr);
  }

  private Cases.Student ready(String cin) throws Exception {
    var s = cases.student();
    var details = cases.validDetails(s);
    details.put("cin", cin);
    cases.saveDetails(s, details).andExpect(status().isOk());
    cases.consent(s, "1.0");
    return s;
  }

  private static Optional<OcrText> text(String... lines) {
    return Optional.of(new OcrText(List.of(lines)));
  }

  private String audit(Cases.Student s) {
    return jdbc.queryForObject("SELECT detail::text FROM review_events e JOIN verification_cases c ON c.id = e.case_id"
        + " WHERE c.student_id = ? AND e.action = 'DOCUMENT_UPLOADED' ORDER BY e.at DESC LIMIT 1", String.class, s.id());
  }

  @Test
  void anIdCardWithTheStudentsNameAndCinIsAcceptedAndNotedAsMatching() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(text("REPUBLIQUE TUNISIENNE", "Carte d'identité nationale",
        s.fullName().toUpperCase(), "N° 0123 4567"));

    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 1)).andExpect(status().isOk());

    assertThat(audit(s)).contains("\"ocr\": \"READ\"").contains("\"nameFound\": true").contains("\"cinFound\": true");
  }

  @Test
  void aMismatchIsAcceptedButNotedSoTheReviewerLooksCloser() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(text("REPUBLIQUE TUNISIENNE", "Carte d'identité nationale",
        "SOMEONE ELSE", "76543210"));

    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 2)).andExpect(status().isOk());

    assertThat(audit(s)).contains("\"nameFound\": false").contains("\"cinFound\": false");
  }

  @Test
  void aPictureWithTextButNoSignOfACardIsRefused() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(text("Menu du jour", "Salade", "Poulet grillé", "12 dinars"));

    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 3)).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("FILE_REJECTED")).andExpect(jsonPath("$.errors[0].code").value("NOT_A_CARD"));
    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 4)).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("NOT_A_CARD"));
  }

  @Test
  void aStudentCardWithItsSchoolAndWordsIsAccepted() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(text("ISTICOM Sousse", "Carte d'étudiant", s.fullName()));

    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 5)).andExpect(status().isOk());

    assertThat(audit(s)).contains("\"nameFound\": true").doesNotContain("cinFound");
  }

  @Test
  void whenNothingCouldBeReadTheFileIsAcceptedAsNotRead() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(Optional.empty());

    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 6)).andExpect(status().isOk());

    assertThat(audit(s)).contains("\"ocr\": \"NOT_READ\"");
  }

  @Test
  void theBackOfTheCardIsNeverRead() throws Exception {
    var s = ready("01234567");

    cases.upload(s, KIND_CIN_BACK, TestImages.sharpJpeg(900, 700, 7)).andExpect(status().isOk());

    verify(ocr, never()).read(any());
  }

  @Test
  void theVerdictsAreKeptOnTheDocumentAndShownToTheStudent() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(text("REPUBLIQUE TUNISIENNE", "Carte d'identité nationale", "N° 76543210"));
    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 9)).andExpect(status().isOk());
    when(ocr.read(any())).thenReturn(Optional.empty());
    cases.upload(s, KIND_CARD, TestImages.sharpJpeg(900, 700, 10)).andExpect(status().isOk());
    cases.upload(s, KIND_CIN_BACK, TestImages.sharpJpeg(900, 700, 11)).andExpect(status().isOk());

    var rows = jdbc.queryForList("SELECT kind, ocr_status, ocr_name_found, ocr_cin_found FROM verification_documents d"
        + " JOIN verification_cases c ON c.id = d.case_id WHERE c.student_id = ? ORDER BY kind", s.id());
    assertThat(rows).extracting(r -> r.get("kind") + ":" + r.get("ocr_status") + ":" + r.get("ocr_name_found") + ":" + r.get("ocr_cin_found"))
        .containsExactly("CIN_BACK:null:null:null", "CIN_FRONT:READ:false:false", "STUDENT_CARD:NOT_READ:null:null");
    sessions.get("/api/v1/verification/me", s.token()).andExpect(status().isOk())
        .andExpect(jsonPath("$.documents[?(@.kind=='CIN_FRONT')].ocr.status").value("READ"))
        .andExpect(jsonPath("$.documents[?(@.kind=='CIN_FRONT')].ocr.nameFound").value(false))
        .andExpect(jsonPath("$.documents[?(@.kind=='STUDENT_CARD')].ocr.status").value("NOT_READ"))
        .andExpect(jsonPath("$.documents[?(@.kind=='CIN_BACK')].ocr").isEmpty());
  }

  @Test
  void whatWasReadIsNotKeptAnywhere() throws Exception {
    var s = ready("01234567");
    when(ocr.read(any())).thenReturn(text("REPUBLIQUE TUNISIENNE", "Carte d'identité nationale", "N° 01234567"));

    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 8)).andExpect(status().isOk());

    assertThat(audit(s)).doesNotContain("01234567").doesNotContain("REPUBLIQUE");
  }
}
