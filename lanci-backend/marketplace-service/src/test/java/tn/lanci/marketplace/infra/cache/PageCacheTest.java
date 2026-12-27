package tn.lanci.marketplace.infra.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.support.MutableClock;

class PageCacheTest {

  private final MutableClock clock = new MutableClock(Instant.parse("2030-01-01T10:00:00Z"));
  private final InMemoryPageCache cache = new InMemoryPageCache(clock);

  private static Page<OpportunityView> page(int total) {
    return new Page<>(List.of(), total, 0, 12);
  }

  @Test
  void keepsAnAnswerForAMinuteAndNoLonger() {
    assertThat(cache.get("k")).isEmpty();
    cache.put("k", page(7));
    clock.advance(Duration.ofSeconds(59));
    assertThat(cache.get("k")).map(Page::total).contains(7);
    clock.advance(Duration.ofSeconds(2));
    assertThat(cache.get("k")).isEmpty();
  }

  @Test
  void aNewAnswerReplacesTheOldOneUnderTheSameKey() {
    cache.put("k", page(1));
    cache.put("k", page(2));
    assertThat(cache.get("k")).map(Page::total).contains(2);
  }

  @Test
  void leastRecentlyUsedEntriesLeaveFirstWhenFull() {
    for (int i = 0; i < InMemoryPageCache.MAX_ENTRIES; i++) {
      cache.put("k" + i, page(i));
    }
    assertThat(cache.get("k0")).isPresent(); // k0 is used again, so k1 is now the oldest
    cache.put("extra", page(-1));
    assertThat(cache.get("k1")).isEmpty();
    assertThat(cache.get("k0")).isPresent();
    assertThat(cache.get("extra")).isPresent();
  }
}
