package tn.lanci.marketplace.it.limits;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tn.lanci.marketplace.it.support.MarketTestBase;

/** Small limits for this context only: browse 3, detail 2, apply 2, write 3 per minute. */
@TestPropertySource(properties = {
    "lanci.marketplace.rate-limit.browse=3", "lanci.marketplace.rate-limit.detail=2",
    "lanci.marketplace.rate-limit.apply=2", "lanci.marketplace.rate-limit.write=3"})
class RateLimitIT extends MarketTestBase {

  private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger(1);
  private static final Map<String, Object> MESSAGE = Map.of("message", "I would love to work on this project.");

  private static String newAddress() {
    return "10.9.0." + NEXT_ADDRESS.getAndIncrement();
  }

  private ResultActions browse(String address, Person who) throws Exception {
    var request = MockMvcRequestBuilders.get("/api/v1/opportunities").header("X-Real-IP", address);
    if (who != null) {
      request.header("Authorization", "Bearer " + who.token());
    }
    return mvc.perform(request);
  }

  @Test
  void aVisitorIsLimitedByAddressAndEveryAnswerSaysHowMuchIsLeft() throws Exception {
    String address = newAddress();
    for (int left = 2; left >= 0; left--) {
      browse(address, null).andExpect(status().isOk()).andExpect(header().string("X-RateLimit-Limit", "3"))
          .andExpect(header().string("X-RateLimit-Remaining", String.valueOf(left)));
    }
    browse(address, null).andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(header().string("Content-Type", containsString("application/problem+json")))
        .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
        .andExpect(jsonPath("$.retryAfterSeconds", greaterThanOrEqualTo(1)));
    browse(newAddress(), null).andExpect(status().isOk()); // someone else is not affected
  }

  @Test
  void aSignedInUserIsLimitedAsThemselvesWhateverTheAddress() throws Exception {
    Person me = student();
    for (int i = 0; i < 3; i++) {
      browse(newAddress(), me).andExpect(status().isOk());
    }
    browse(newAddress(), me).andExpect(status().isTooManyRequests()); // a new address does not help
    browse(newAddress(), student()).andExpect(status().isOk());
  }

  @Test
  void readingOneOpportunityHasItsOwnLimit() throws Exception {
    Posted posted = postedBy("Detail limit", "LOGO", "Tunis");
    Person me = student();
    String url = "/api/v1/opportunities/" + posted.opportunityId();
    call("GET", url, me, null).andExpect(status().isOk());
    call("GET", url, me, null).andExpect(status().isOk());
    call("GET", url, me, null).andExpect(status().isTooManyRequests());
    browse(newAddress(), me).andExpect(status().isOk()); // the list has its own counter
  }

  @Test
  void applyingIsLimitedPerStudent() throws Exception {
    Person me = verifiedStudent();
    for (int i = 0; i < 2; i++) {
      Posted posted = postedBy("Apply limit " + i, "LOGO", "Tunis");
      call("POST", "/api/v1/opportunities/" + posted.opportunityId() + "/applications", me, MESSAGE)
          .andExpect(status().isCreated());
    }
    Posted third = postedBy("Apply limit 3", "LOGO", "Tunis");
    call("POST", "/api/v1/opportunities/" + third.opportunityId() + "/applications", me, MESSAGE)
        .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED"));
    Person other = verifiedStudent();
    call("POST", "/api/v1/opportunities/" + third.opportunityId() + "/applications", other, MESSAGE)
        .andExpect(status().isCreated());
  }

  @Test
  void aBusinessChangingThingsIsLimitedButItsCompanyPageIsNot() throws Exception {
    Person owner = business();
    for (int i = 0; i < 5; i++) {
      call("PUT", "/api/v1/company/me", owner, company()).andExpect(status().isOk());
    }
    for (int i = 0; i < 3; i++) {
      call("POST", "/api/v1/business/opportunities", owner, opportunity("Write limit " + i, "LOGO", "Tunis", 20))
          .andExpect(status().isCreated());
    }
    call("POST", "/api/v1/business/opportunities", owner, opportunity("Write limit 4", "LOGO", "Tunis", 20))
        .andExpect(status().isTooManyRequests());
    call("GET", "/api/v1/business/opportunities", owner, null).andExpect(status().isOk()); // reading mine: not limited
  }
}
