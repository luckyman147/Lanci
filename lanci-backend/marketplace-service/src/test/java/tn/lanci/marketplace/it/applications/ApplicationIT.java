package tn.lanci.marketplace.it.applications;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** P-01, P-02, V-07: only verified students apply; the student tracks, the business answers. */
class ApplicationIT extends MarketTestBase {

  @Autowired JdbcTemplate jdbc;

  private static final Map<String, String> MESSAGE = Map.of("message", "I have designed three logos for local shops.");

  private String applyUrl(Posted p) {
    return "/api/v1/opportunities/" + p.opportunityId() + "/applications";
  }

  @Test
  void aVerifiedStudentApplies_andTheBusinessSeesTheirNameAndSchoolFromIdentity() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();

    call("POST", applyUrl(p), s, MESSAGE).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNotEmpty());

    call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", p.owner(), null)
        .andExpect(jsonPath("$[0].studentId").value(s.id().toString()))
        .andExpect(jsonPath("$[0].studentName").value("Yosri Ben Salah"))
        .andExpect(jsonPath("$[0].school").value("ISTICOM Sousse"))
        .andExpect(jsonPath("$[0].fieldOfStudy").value("Computer science"))
        .andExpect(jsonPath("$[0].message").value(MESSAGE.get("message")));
  }

  @Test
  void aStudentWhoIsNotVerifiedCannotApplyAndNothingIsStored() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");

    call("POST", applyUrl(p), student(), MESSAGE).andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("STUDENT_NOT_VERIFIED"));

    call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", p.owner(), null)
        .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void ifIdentityCannotAnswerNobodyApplies() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    students.down = true;
    try {
      call("POST", applyUrl(p), s, MESSAGE).andExpect(status().isServiceUnavailable());
    } finally {
      students.down = false;
    }
  }

  @Test
  void aStudentAppliesOnlyOncePerOpportunity() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    Person s = verifiedStudent();
    call("POST", applyUrl(p), s, MESSAGE).andExpect(status().isCreated());
    call("POST", applyUrl(p), s, MESSAGE).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("ALREADY_APPLIED"));
  }

  @Test
  void theMessageNeedsTenToAThousandCharacters() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    call("POST", applyUrl(p), verifiedStudent(), Map.of("message", "hi")).andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.errors[0].code").value("MESSAGE_TOO_SHORT"));
    call("POST", applyUrl(p), verifiedStudent(), Map.of("message", "x".repeat(1001)))
        .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
  }

  @Test
  void nobodyAppliesToAPausedClosedOrExpiredOpportunity() throws Exception {
    Posted paused = postedBy("Paused", "LOGO", "Tunis");
    call("POST", "/api/v1/business/opportunities/" + paused.opportunityId() + "/pause", paused.owner(), Map.of());
    call("POST", applyUrl(paused), verifiedStudent(), MESSAGE).andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("OPPORTUNITY_CLOSED"));

    Posted expired = postedBy("Expired", "LOGO", "Tunis");
    jdbc.update("UPDATE opportunities SET deadline = current_date - 1 WHERE id = ?::uuid", expired.opportunityId());
    call("POST", applyUrl(expired), verifiedStudent(), MESSAGE).andExpect(status().isConflict());
    call("POST", "/api/v1/opportunities/" + java.util.UUID.randomUUID() + "/applications", verifiedStudent(), MESSAGE)
        .andExpect(status().isNotFound());
  }

  @Test
  void aBusinessCannotApplyAndAStudentCannotReadApplicants() throws Exception {
    Posted p = postedBy("Logo", "LOGO", "Tunis");
    call("POST", applyUrl(p), business(), MESSAGE).andExpect(status().isForbidden());
    call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", student(), null)
        .andExpect(status().isForbidden());
    call("POST", applyUrl(p), null, MESSAGE).andExpect(status().isUnauthorized());
  }

  @Test
  void theStudentTracksTheApplicationFromSentToSeenToTheAnswer() throws Exception {
    Posted p = postedBy("Track me", "WEB", "Tunis");
    Person s = verifiedStudent();
    call("POST", applyUrl(p), s, MESSAGE);

    call("GET", "/api/v1/applications/mine", s, null).andExpect(jsonPath("$[0].status").value("SENT"))
        .andExpect(jsonPath("$[0].opportunityTitle").value("Track me"))
        .andExpect(jsonPath("$[0].companyName").value("Café El Medina"));

    String id = json(call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications",
        p.owner(), null)).get(0).get("id").asText();
    call("GET", "/api/v1/applications/mine", s, null).andExpect(jsonPath("$[0].status").value("SEEN"));

    call("POST", "/api/v1/business/applications/" + id + "/answer", p.owner(), Map.of("status", "SHORTLISTED"))
        .andExpect(status().isNoContent());
    call("GET", "/api/v1/applications/mine", s, null).andExpect(jsonPath("$[0].status").value("SHORTLISTED"));
    call("GET", "/api/v1/opportunities/" + p.opportunityId(), s, null).andExpect(jsonPath("$.myApplication").value("SHORTLISTED"));
  }

  @Test
  void onlyTheAllowedAnswersAreAcceptedAndOnlyFromTheOwningBusiness() throws Exception {
    Posted p = postedBy("Answers", "LOGO", "Tunis");
    call("POST", applyUrl(p), verifiedStudent(), MESSAGE);
    String id = json(call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications",
        p.owner(), null)).get(0).get("id").asText();
    String url = "/api/v1/business/applications/" + id + "/answer";

    call("POST", url, p.owner(), Map.of("status", "ACCEPTED")).andExpect(status().isConflict());
    Person other = business();
    call("PUT", "/api/v1/company/me", other, company());
    call("POST", url, other, Map.of("status", "SHORTLISTED")).andExpect(status().isNotFound());
    call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", other, null)
        .andExpect(status().isNotFound());

    call("POST", url, p.owner(), Map.of("status", "SHORTLISTED")).andExpect(status().isNoContent());
    call("POST", url, p.owner(), Map.of("status", "ACCEPTED")).andExpect(status().isNoContent());
    call("POST", url, p.owner(), Map.of("status", "DECLINED")).andExpect(status().isConflict());
  }
}
