package tn.lanci.identity.verification.it.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CIN_BACK;
import static tn.lanci.identity.verification.it.support.Cases.KIND_CIN_FRONT;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.identity.verification.it.support.Cases;
import tn.lanci.identity.verification.it.support.VerificationTestBase;
import tn.lanci.identity.verification.support.TestImages;

/** W05: what happens to the files: refusals with a reason, encryption at rest, replacing a file. */
class StudentFilesIT extends VerificationTestBase {

  @Autowired Cases cases;

  @Test
  void aBadFileIsRefusedWithAClearCode() throws Exception {
    var s = cases.student();
    cases.saveDetails(s, cases.validDetails(s));
    cases.consent(s, "1.0");

    refused(cases.upload(s, KIND_CIN_BACK, TestImages.blurryJpeg(900, 700)), "TOO_BLURRY");
    refused(cases.upload(s, KIND_CIN_BACK, TestImages.sharpJpeg(400, 300, 1)), "LOW_RESOLUTION");
    refused(cases.upload(s, KIND_CIN_BACK, "not an image".getBytes(StandardCharsets.UTF_8)), "FILE_TYPE");
    refused(cases.upload(s, KIND_CIN_BACK, new byte[5 * 1024 * 1024 + 1]), "FILE_TOO_LARGE");
    refused(cases.upload(s, KIND_CIN_BACK, new byte[0]), "FILE_EMPTY");
  }

  private void refused(org.springframework.test.web.servlet.ResultActions result, String code) throws Exception {
    result.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FILE_REJECTED"))
        .andExpect(jsonPath("$.errors[0].code").value(code));
  }

  @Test
  void storedFilesAreCiphertextAndReplacingAFileRemovesTheOldOne() throws Exception {
    var s = cases.readyToSubmit();
    String key = jdbc.queryForObject("SELECT d.storage_key FROM verification_documents d JOIN verification_cases c"
        + " ON c.id = d.case_id WHERE c.student_id = ? AND d.kind = 'CIN_FRONT'", String.class, s.id());
    byte[] stored = Files.readAllBytes(STORAGE.resolve(key + ".bin"));
    assertThat(stored[0]).isNotEqualTo((byte) 0xFF);
    assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain("JFIF");

    cases.upload(s, KIND_CIN_FRONT, TestImages.sharpJpeg(900, 700, 99)).andExpect(status().isOk());

    assertThat(Files.exists(STORAGE.resolve(key + ".bin"))).isFalse();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM verification_documents d JOIN verification_cases c"
        + " ON c.id = d.case_id WHERE c.student_id = ?", Integer.class, s.id())).isEqualTo(3);
  }

  @Test
  void aBusinessAccountCannotUseStudentVerification() throws Exception {
    String email = sessions.createUser(tn.lanci.identity.auth.domain.role.Role.BUSINESS);
    String token = sessions.accessToken(email, "web");
    sessions.get("/api/v1/verification/me", token).andExpect(status().isForbidden());
    sessions.get("/api/v1/verification/me", null).andExpect(status().isUnauthorized());
  }
}
