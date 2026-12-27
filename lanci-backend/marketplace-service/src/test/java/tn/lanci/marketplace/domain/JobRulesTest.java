package tn.lanci.marketplace.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.domain.application.ApplicationStatus;
import tn.lanci.marketplace.domain.application.JobRules;
import tn.lanci.marketplace.domain.error.MarketException;

class JobRulesTest {

  @Test
  void theJobMovesOnlyAlongItsSteps() {
    assertThat(JobRules.afterDelivery(ApplicationStatus.ACCEPTED)).isEqualTo(ApplicationStatus.DELIVERED);
    assertThat(JobRules.afterConfirmation(ApplicationStatus.DELIVERED)).isEqualTo(ApplicationStatus.COMPLETED);
    assertThat(JobRules.afterChangeRequest(ApplicationStatus.DELIVERED)).isEqualTo(ApplicationStatus.ACCEPTED);
    for (ApplicationStatus s : ApplicationStatus.values()) {
      if (s != ApplicationStatus.ACCEPTED) {
        assertThatThrownBy(() -> JobRules.afterDelivery(s)).isInstanceOf(MarketException.class);
      }
      if (s != ApplicationStatus.DELIVERED) {
        assertThatThrownBy(() -> JobRules.afterConfirmation(s)).isInstanceOf(MarketException.class);
        assertThatThrownBy(() -> JobRules.afterChangeRequest(s)).isInstanceOf(MarketException.class);
      }
      if (s != ApplicationStatus.COMPLETED) {
        assertThatThrownBy(() -> JobRules.requireCompleted(s)).isInstanceOf(MarketException.class);
      }
    }
  }

  @Test
  void onlyAnHttpsAddressIsAcceptedAsALink() {
    assertThat(JobRules.cleanLink("  https://behance.net/me/work  ")).isEqualTo("https://behance.net/me/work");
    for (String bad : new String[] {"http://x.com", "javascript:alert(1)", "ftp://x.com", "https://", "not a link", ""}) {
      assertThatThrownBy(() -> JobRules.cleanLink(bad)).isInstanceOf(MarketException.class);
    }
    assertThatThrownBy(() -> JobRules.cleanLink("https://x.com/" + "a".repeat(2001))).isInstanceOf(MarketException.class);
  }

  @Test
  void starsAndTextsAreBounded() {
    assertThat(JobRules.cleanStars(1)).isEqualTo(1);
    assertThat(JobRules.cleanStars(5)).isEqualTo(5);
    assertThatThrownBy(() -> JobRules.cleanStars(0)).isInstanceOf(MarketException.class);
    assertThatThrownBy(() -> JobRules.cleanStars(null)).isInstanceOf(MarketException.class);
    assertThat(JobRules.cleanComment(null)).isEmpty();
    assertThatThrownBy(() -> JobRules.cleanNote("  ", "note")).isInstanceOf(MarketException.class);
  }
}
