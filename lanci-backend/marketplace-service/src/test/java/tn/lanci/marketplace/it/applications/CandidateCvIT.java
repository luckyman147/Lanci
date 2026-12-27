package tn.lanci.marketplace.it.applications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** The business sees each candidate's offer and CV; the student keeps one CV and each application keeps a copy. */
class CandidateCvIT extends MarketTestBase {

  private static final Map<String, Object> BASE = Map.of("message", "I have designed three logos for local shops.");

  private static byte[] pdf(String marker) {
    return ("%PDF-1.4\n" + marker + "\n%%EOF").getBytes(StandardCharsets.US_ASCII);
  }

  private ResultActions putCv(Person me, byte[] bytes, String name) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.multipart("/api/v1/portfolio/cv")
        .file(new MockMultipartFile("file", name, "application/pdf", bytes))
        .with(request -> {
          request.setMethod("PUT");
          return request;
        }).header(HttpHeaders.AUTHORIZATION, "Bearer " + me.token()));
  }

  private String applicationsUrl(Posted p) {
    return "/api/v1/business/opportunities/" + p.opportunityId() + "/applications";
  }

  private String apply(Posted p, Person student, Map<String, Object> body) throws Exception {
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", student, body)
        .andExpect(status().isCreated());
    return json(call("GET", applicationsUrl(p), p.owner(), null)).get(0).get("id").asText();
  }

  @Test
  void theBusinessSeesTheOfferAndDownloadsTheCvOfEachCandidate() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    putCv(s, pdf("version one"), "My CV (final).pdf").andExpect(status().isOk())
        .andExpect(jsonPath("$.present").value(true)).andExpect(jsonPath("$.fileName").value("My CV final.pdf"));

    String id = apply(p, s, Map.of("message", BASE.get("message"), "offerPrice", 450));

    call("GET", applicationsUrl(p), p.owner(), null).andExpect(jsonPath("$[0].offerPrice").value(450))
        .andExpect(jsonPath("$[0].hasCv").value(true)).andExpect(jsonPath("$[0].cvFileName").value("My CV final.pdf"));

    byte[] body = call("GET", "/api/v1/business/applications/" + id + "/cv", p.owner(), null)
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    assertThat(new String(body, StandardCharsets.US_ASCII)).contains("version one");
  }

  @Test
  void theStudentCanReadTheirOwnCvBackButNobodyElseCan() throws Exception {
    Person s = student();
    call("GET", "/api/v1/portfolio/cv/file", s, null).andExpect(status().isNotFound());
    putCv(s, pdf("my own file"), "cv.pdf").andExpect(status().isOk());

    var response = call("GET", "/api/v1/portfolio/cv/file", s, null).andExpect(status().isOk()).andReturn().getResponse();
    assertThat(new String(response.getContentAsByteArray(), StandardCharsets.US_ASCII)).contains("my own file");
    assertThat(response.getContentType()).isEqualTo("application/pdf");
    assertThat(response.getHeader("Content-Disposition")).startsWith("inline");
    assertThat(response.getHeader("Cache-Control")).contains("no-store");
    call("GET", "/api/v1/portfolio/cv/file", student(), null).andExpect(status().isNotFound());
    call("GET", "/api/v1/portfolio/cv/file", business(), null).andExpect(status().isForbidden());
  }

  @Test
  void replacingTheCvLaterDoesNotChangeWhatTheBusinessAlreadyReceived() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    putCv(s, pdf("old cv"), "cv.pdf");
    String id = apply(p, s, BASE);

    putCv(s, pdf("new cv"), "cv.pdf").andExpect(status().isOk());

    byte[] body = call("GET", "/api/v1/business/applications/" + id + "/cv", p.owner(), null)
        .andReturn().getResponse().getContentAsByteArray();
    assertThat(new String(body, StandardCharsets.US_ASCII)).contains("old cv").doesNotContain("new cv");
  }

  @Test
  void aCandidateWithoutCvOrOffer_orWhoChoseNotToAttach_isShownWithoutThem() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person none = verifiedStudent();
    apply(p, none, BASE);

    Person optOut = verifiedStudent();
    putCv(optOut, pdf("private"), "cv.pdf");
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", optOut,
        Map.of("message", BASE.get("message"), "attachCv", false)).andExpect(status().isCreated());

    JsonNode list = json(call("GET", applicationsUrl(p), p.owner(), null));
    assertThat(list).hasSize(2);
    for (JsonNode candidate : list) {
      assertThat(candidate.get("hasCv").asBoolean()).isFalse();
      assertThat(candidate.has("offerPrice")).isFalse(); // null fields are left out of the answer
      call("GET", "/api/v1/business/applications/" + candidate.get("id").asText() + "/cv", p.owner(), null)
          .andExpect(status().isNotFound());
    }
  }

  @Test
  void onlyTheOwnerOfTheOpportunityCanReadACv() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    putCv(s, pdf("secret"), "cv.pdf");
    String id = apply(p, s, BASE);
    String url = "/api/v1/business/applications/" + id + "/cv";

    Person other = business();
    call("PUT", "/api/v1/company/me", other, company());
    call("GET", url, other, null).andExpect(status().isNotFound());
    call("GET", url, s, null).andExpect(status().isForbidden());
    call("GET", url, null, null).andExpect(status().isUnauthorized());
  }

  @Test
  void onlyAPdfWithinTheLimitIsAccepted_andTheOfferMustBeInRange() throws Exception {
    Person s = verifiedStudent();
    putCv(s, "not a pdf".getBytes(StandardCharsets.US_ASCII), "cv.pdf").andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("FILE_TYPE"));
    putCv(s, new byte[0], "cv.pdf").andExpect(status().isUnprocessableEntity());
    byte[] huge = new byte[5 * 1024 * 1024 + 10];
    System.arraycopy(pdf("x"), 0, huge, 0, 8);
    putCv(s, huge, "cv.pdf").andExpect(status().isUnprocessableEntity());

    Posted p = postedBy("Logo", "LOGO", "Tunis");
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", s,
        Map.of("message", BASE.get("message"), "offerPrice", -5)).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("OUT_OF_RANGE"));
  }

  @Test
  void aFailedApplicationLeavesNoCopyBehind_andTheStudentCanRemoveTheCv() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    putCv(s, pdf("cv"), "cv.pdf");
    apply(p, s, BASE);
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", s, BASE)
        .andExpect(status().isConflict());

    call("DELETE", "/api/v1/portfolio/cv", s, null).andExpect(status().isNoContent());
    call("GET", "/api/v1/portfolio/cv", s, null).andExpect(jsonPath("$.present").value(false));
  }
}
