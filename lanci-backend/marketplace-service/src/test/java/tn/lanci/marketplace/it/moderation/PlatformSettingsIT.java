package tn.lanci.marketplace.it.moderation;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tn.lanci.marketplace.it.support.MarketTestBase;
import tn.lanci.marketplace.it.support.TestSecurity.FixedSettings;

/** What staff tune in the back office changes how chat behaves, without a restart. */
class PlatformSettingsIT extends MarketTestBase {

  @Autowired FixedSettings settings;

  @AfterEach
  void reset() {
    settings.chatMax = 30;
    settings.reviewDays = 14;
  }

  @Test
  void theChatSpeedLimitFollowsTheSetting() throws Exception {
    Posted p = postedBy("Limit", "LOGO", "Tunis");
    Person s = verifiedStudent();
    call("POST", "/api/v1/opportunities/" + p.opportunityId() + "/applications", s,
        Map.of("message", "I have designed three logos for local shops.")).andExpect(status().isCreated());
    String id = json(call("GET", "/api/v1/business/opportunities/" + p.opportunityId() + "/applications", p.owner(), null))
        .get(0).get("id").asText();
    for (String st : new String[] {"SHORTLISTED", "ACCEPTED"}) {
      call("POST", "/api/v1/business/applications/" + id + "/answer", p.owner(), Map.of("status", st));
    }

    settings.chatMax = 2;
    call("POST", "/api/v1/applications/" + id + "/messages", s, Map.of("body", "one")).andExpect(status().isCreated());
    call("POST", "/api/v1/applications/" + id + "/messages", s, Map.of("body", "two")).andExpect(status().isCreated());
    call("POST", "/api/v1/applications/" + id + "/messages", s, Map.of("body", "three")).andExpect(status().isTooManyRequests());

    settings.chatMax = 5;
    call("POST", "/api/v1/applications/" + id + "/messages", s, Map.of("body", "three")).andExpect(status().isCreated());
  }
}
