package tn.lanci.marketplace.app.opportunity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.MarketModels.Search;
import tn.lanci.marketplace.app.port.MarketPorts.CacheVersions;
import tn.lanci.marketplace.app.port.MarketPorts.OpportunityRepository;
import tn.lanci.marketplace.app.port.MarketPorts.PageCache;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.support.MutableClock;

/** The versioned cache: same question, same data, one search; any change or a new day, a new search. */
class BrowseCachingTest {

  private final OpportunityRepository repository = mock(OpportunityRepository.class);
  private final AtomicLong version = new AtomicLong(1);
  private final Map<String, Page<OpportunityView>> stored = new HashMap<>();
  private final MutableClock clock = new MutableClock(Instant.parse("2030-01-01T10:00:00Z"));
  private final BrowseOpportunities browse = new BrowseOpportunities(repository, new CacheVersions() {
    @Override
    public long current(String name) {
      return version.get();
    }
  }, new PageCache() {
    @Override
    public Optional<Page<OpportunityView>> get(String key) {
      return Optional.ofNullable(stored.get(key));
    }

    @Override
    public void put(String key, Page<OpportunityView> page) {
      stored.put(key, page);
    }
  }, clock);

  BrowseCachingTest() {
    when(repository.search(any(Search.class))).thenAnswer(i -> new Page<OpportunityView>(List.of(), 3, 0, 12));
  }

  private Page<OpportunityView> list(String text) {
    return browse.search(text, null, null, null, 0, 12);
  }

  @Test
  void theSameQuestionIsSearchedOnceWhileNothingChanges() {
    list("logo");
    list("logo");
    list("  logo ");
    verify(repository, times(1)).search(any(Search.class));
  }

  @Test
  void differentQuestionsAreDifferentEntries() {
    list("logo");
    list("photo");
    browse.search("logo", "Tunis", OpportunityType.LOGO, null, 1, 12);
    verify(repository, times(3)).search(any(Search.class));
  }

  @Test
  void anyChangeMakesTheCachedAnswersObsolete() {
    list("logo");
    version.incrementAndGet(); // an opportunity was posted, edited, paused, closed or deleted
    list("logo");
    verify(repository, times(2)).search(any(Search.class));
  }

  @Test
  void aNewDayInTunisIsANewAnswerBecauseDeadlinesPass() {
    list("logo");
    clock.advance(Duration.ofDays(1));
    list("logo");
    verify(repository, times(2)).search(any(Search.class));
  }

  @Test
  void theEtagFollowsTheVersionAndTheDay() {
    String first = browse.etag();
    assertThat(first).isEqualTo(browse.etag()).startsWith("W/\"opportunities-v1-2030-01-01");
    version.incrementAndGet();
    assertThat(browse.etag()).isNotEqualTo(first).contains("-v2-");
    clock.advance(Duration.ofDays(1));
    assertThat(browse.etag()).contains("2030-01-02");
  }

  @Test
  void pageSizeIsCappedAtFifty() {
    browse.search(null, null, null, null, -3, 500);
    verify(repository).search(org.mockito.ArgumentMatchers.argThat(s -> s.size() == 50 && s.page() == 0));
  }
}
