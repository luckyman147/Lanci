package tn.lanci.identity.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.identity.auth.domain.role.Role;
import tn.lanci.identity.auth.it.support.IntegrationTestBase;
import tn.lanci.identity.auth.it.support.Sessions.StaffSession;
import tn.lanci.identity.verification.support.TestImages;

/** A business proves it is a real company; a reviewer decides; the owner is told and the platform learns the result. */
class CompanyVerificationIT extends IntegrationTestBase {

  private static final String ME = "/api/v1/verification/company/me";
  private static final String REVIEW = "/api/v1/admin/verification/companies";

  @Autowired CompanyVerificationService service;

  private final java.time.Instant start = java.time.Instant.now();

  @AfterEach
  void restoreClock() {
    clock.set(start);
  }

  private record Business(String email, UUID id, String token) {}

  private Business business() throws Exception {
    String email = sessions.createUser(Role.BUSINESS);
    UUID id = jdbc.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
    return new Business(email, id, sessions.accessToken(email, "web"));
  }

  private static String taxId() {
    return String.format("%07d", (int) (Math.random() * 9_000_000) + 1_000_000) + "A";
  }

  private Map<String, Object> details(String tax) {
    return Map.of("legalName", "Cafe Nour SARL", "taxId", tax, "registryNumber", "B01234562020",
        "representativeName", "Karim Ben Ali");
  }

  private ResultActions put(String path, String token, Object body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.put(path).contentType("application/json").header("X-LANCI-App", "web")
        .content(mapper.writeValueAsString(body)).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private ResultActions upload(Business b, String kind, byte[] bytes) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.multipart(ME + "/documents")
        .file(new MockMultipartFile("file", "scan.jpg", "image/jpeg", bytes)).param("kind", kind)
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + b.token()));
  }

  /** Details, consent and both documents, then submitted. */
  private Business submitted(String tax) throws Exception {
    Business b = business();
    put(ME + "/details", b.token(), details(tax)).andExpect(status().isOk());
    sessions.post(ME + "/consent", "web", b.token(), Map.of("version", "1.0")).andExpect(status().isOk());
    upload(b, "REGISTRY_EXTRACT", TestImages.sharpJpeg(900, 700, 21)).andExpect(status().isOk());
    upload(b, "REPRESENTATIVE_ID", TestImages.sharpJpeg(900, 700, 22)).andExpect(status().isOk());
    sessions.post(ME + "/submit", "web", b.token(), Map.of()).andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PENDING"));
    return b;
  }

  private UUID caseOf(Business b) {
    return jdbc.queryForObject("SELECT id FROM company_verifications WHERE owner_id = ?", UUID.class, b.id());
  }

  private StaffSession reviewer() throws Exception {
    return sessions.staff(Role.REVIEWER);
  }

  @Test
  void aBusinessThatHasNotStartedSeesNotStarted() throws Exception {
    Business b = business();
    sessions.get(ME, b.token()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOT_STARTED"))
        .andExpect(jsonPath("$.currentPrivacyVersion").value("1.0"));
  }

  @Test
  void everyProblemOfTheFormIsReportedNextToItsField() throws Exception {
    Business b = business();
    put(ME + "/details", b.token(), Map.of("legalName", "", "taxId", "123", "registryNumber", "!!", "representativeName", "K"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='legalName')].code").value("REQUIRED"))
        .andExpect(jsonPath("$.errors[?(@.field=='taxId')].code").value("TAX_ID_FORMAT"))
        .andExpect(jsonPath("$.errors[?(@.field=='registryNumber')].code").value("REGISTRY_FORMAT"))
        .andExpect(jsonPath("$.errors[?(@.field=='representativeName')].code").value("LENGTH"));
  }

  @Test
  void theTaxNumberIsAcceptedInItsUsualWritings() throws Exception {
    Business b = business();
    for (String tax : new String[] {"1234567A", "1234567/a", "1234567 A", "1234567ABM000", "1234567/A/B/M/000"}) {
      put(ME + "/details", b.token(), details(tax)).andExpect(status().isOk());
    }
    put(ME + "/details", b.token(), details("1234567ABM000")).andExpect(jsonPath("$.details.taxId").value("1234567ABM000"));
  }

  @Test
  void nothingIsUploadedBeforeTheNoticeIsAcceptedAndNothingIsSubmittedWithoutBothDocuments() throws Exception {
    Business b = business();
    put(ME + "/details", b.token(), details(taxId())).andExpect(status().isOk());
    upload(b, "REGISTRY_EXTRACT", TestImages.sharpJpeg(900, 700, 1)).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));

    sessions.post(ME + "/consent", "web", b.token(), Map.of("version", "0.1")).andExpect(status().isUnprocessableEntity());
    sessions.post(ME + "/consent", "web", b.token(), Map.of("version", "1.0")).andExpect(status().isOk());
    upload(b, "REGISTRY_EXTRACT", TestImages.sharpJpeg(900, 700, 2)).andExpect(status().isOk());
    sessions.post(ME + "/submit", "web", b.token(), Map.of()).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='REPRESENTATIVE_ID')].code").value("REQUIRED"));
    upload(b, "OTHER", TestImages.sharpJpeg(900, 700, 3)).andExpect(status().isUnprocessableEntity());
  }

  @Test
  void aBlurryOrFakeFileIsRefusedLikeForStudents() throws Exception {
    Business b = business();
    put(ME + "/details", b.token(), details(taxId())).andExpect(status().isOk());
    sessions.post(ME + "/consent", "web", b.token(), Map.of("version", "1.0")).andExpect(status().isOk());

    upload(b, "REGISTRY_EXTRACT", TestImages.blurryJpeg(900, 700)).andExpect(status().isUnprocessableEntity());
    upload(b, "REGISTRY_EXTRACT", "not an image at all".getBytes()).andExpect(status().isUnprocessableEntity());
  }

  @Test
  void aTaxNumberCannotBeLiveOnTwoAccounts() throws Exception {
    String tax = taxId();
    submitted(tax);

    Business other = business();
    put(ME + "/details", other.token(), details(tax)).andExpect(status().isOk());
    sessions.post(ME + "/consent", "web", other.token(), Map.of("version", "1.0")).andExpect(status().isOk());
    upload(other, "REGISTRY_EXTRACT", TestImages.sharpJpeg(900, 700, 31)).andExpect(status().isOk());
    upload(other, "REPRESENTATIVE_ID", TestImages.sharpJpeg(900, 700, 32)).andExpect(status().isOk());
    sessions.post(ME + "/submit", "web", other.token(), Map.of()).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[?(@.field=='taxId')].code").value("TAX_ID_ALREADY_USED"));
  }

  @Test
  void aReviewerApprovesAndTheOwnerIsToldInTheBellAndByTheEvent() throws Exception {
    Business b = submitted(taxId());
    StaffSession reviewer = reviewer();

    JsonNode queue = sessions.json(sessions.get(REVIEW + "?tab=PENDING", reviewer.accessToken()).andExpect(status().isOk()));
    assertThat(queue.get("rows").findValuesAsText("id")).contains(caseOf(b).toString());

    sessions.get(REVIEW + "/" + caseOf(b), reviewer.accessToken()).andExpect(status().isOk())
        .andExpect(jsonPath("$.details.legalName").value("Cafe Nour SARL")).andExpect(jsonPath("$.documents.length()").value(2))
        .andExpect(jsonPath("$.ownerEmail").value(b.email()));
    var file = sessions.get(REVIEW + "/" + caseOf(b) + "/documents/REGISTRY_EXTRACT", reviewer.accessToken())
        .andExpect(status().isOk()).andReturn().getResponse();
    assertThat(file.getContentAsByteArray()).isNotEmpty();
    assertThat(file.getHeader("Cache-Control")).contains("no-store");

    sessions.post(REVIEW + "/" + caseOf(b) + "/approve", "backoffice", reviewer.accessToken(), Map.of())
        .andExpect(status().isNoContent());

    sessions.get(ME, b.token()).andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.validUntil").isNotEmpty());
    assertThat(sessions.json(sessions.get("/api/v1/auth/me/inbox", b.token())).get("items").get(0).get("type").asText())
        .isEqualTo("COMPANY_VERIFICATION_APPROVED");
    Map<String, Object> event = jdbc.queryForMap("SELECT payload->'data'->>'decision' AS decision,"
        + " payload->'data'->>'ownerId' AS owner, payload->'data'->>'validUntil' AS until FROM outbox_events"
        + " WHERE type = 'company.verification-decided' AND payload->'data'->>'ownerId' = ?", b.id().toString());
    assertThat(event.get("decision")).isEqualTo("APPROVED");
    assertThat(event.get("until")).isNotNull();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM review_events WHERE case_id = ? AND action LIKE 'COMPANY_%'",
        Integer.class, caseOf(b))).isGreaterThanOrEqualTo(4); // uploads, submit, document opened, approval
  }

  @Test
  void aRejectionNeedsAReasonAndTheBusinessCanFixAndSendAgain() throws Exception {
    Business b = submitted(taxId());
    StaffSession reviewer = reviewer();
    String reject = REVIEW + "/" + caseOf(b) + "/reject";

    sessions.post(reject, "backoffice", reviewer.accessToken(), Map.of("note", "no reason")).andExpect(status().isUnprocessableEntity());
    sessions.post(reject, "backoffice", reviewer.accessToken(), Map.of("reason", "UNREADABLE", "note", "The stamp is cut off."))
        .andExpect(status().isNoContent());

    sessions.get(ME, b.token()).andExpect(jsonPath("$.status").value("REJECTED"))
        .andExpect(jsonPath("$.decision.reasonCode").value("UNREADABLE"))
        .andExpect(jsonPath("$.decision.note").value("The stamp is cut off."));
    assertThat(sessions.json(sessions.get("/api/v1/auth/me/inbox", b.token())).get("items").get(0).get("type").asText())
        .isEqualTo("COMPANY_VERIFICATION_REJECTED");

    sessions.post(ME + "/restart", "web", b.token(), Map.of()).andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DRAFT")).andExpect(jsonPath("$.attempt").value(2))
        .andExpect(jsonPath("$.documents.length()").value(0)).andExpect(jsonPath("$.details.legalName").value("Cafe Nour SARL"));
    sessions.post(ME + "/submit", "web", b.token(), Map.of()).andExpect(status().isUnprocessableEntity()); // notice and files again
  }

  @Test
  void aCaseCanOnlyBeDecidedOnceAndAStudentOrBusinessCannotReviewOrReadAnotherBusiness() throws Exception {
    Business b = submitted(taxId());
    StaffSession reviewer = reviewer();
    sessions.post(REVIEW + "/" + caseOf(b) + "/approve", "backoffice", reviewer.accessToken(), Map.of()).andExpect(status().isNoContent());
    sessions.post(REVIEW + "/" + caseOf(b) + "/approve", "backoffice", reviewer.accessToken(), Map.of()).andExpect(status().isConflict());

    Business other = business();
    sessions.get(REVIEW, other.token()).andExpect(status().isForbidden());
    sessions.post(REVIEW + "/" + caseOf(b) + "/approve", "web", other.token(), Map.of()).andExpect(status().isForbidden());
    sessions.get(ME, other.token()).andExpect(jsonPath("$.status").value("NOT_STARTED")); // never b's case
    String student = sessions.accessToken(sessions.createUser(Role.STUDENT), "web");
    sessions.get(ME, student).andExpect(status().isForbidden());
  }

  @Test
  void aSupportMemberCannotOpenTheDocumentsOnlyAReviewerCan() throws Exception {
    Business b = submitted(taxId());
    StaffSession support = sessions.staff(Role.SUPPORT);

    sessions.get(REVIEW + "/" + caseOf(b) + "/documents/REGISTRY_EXTRACT", support.accessToken()).andExpect(status().isForbidden());
  }

  @Test
  void theDocumentsAreDeletedThirtyDaysAfterTheDecision() throws Exception {
    Business b = submitted(taxId());
    StaffSession reviewer = reviewer();
    sessions.post(REVIEW + "/" + caseOf(b) + "/approve", "backoffice", reviewer.accessToken(), Map.of()).andExpect(status().isNoContent());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM company_documents WHERE verification_id = ?", Integer.class, caseOf(b))).isEqualTo(2);

    clock.advance(Duration.ofDays(29));
    service.purge();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM company_documents WHERE verification_id = ?", Integer.class, caseOf(b))).isEqualTo(2);

    clock.advance(Duration.ofDays(2));
    service.purge();
    assertThat(jdbc.queryForObject("SELECT count(*) FROM company_documents WHERE verification_id = ?", Integer.class, caseOf(b))).isZero();
  }
}
