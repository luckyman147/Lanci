package tn.lanci.marketplace.infra.cache;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.port.MarketPorts.PageCache;

/**
 * Recently used answers, least recently used leave first, and none lives longer than a minute. The key holds
 * the data version, so an answer from before a change is simply never asked for again and ages out.
 */
@Component
public class InMemoryPageCache implements PageCache {

  static final int MAX_ENTRIES = 500;
  static final long TTL_MILLIS = 60_000;

  private record Entry(long expiresAt, Page<OpportunityView> page) {}

  private final Clock clock;
  private final Map<String, Entry> entries = new LinkedHashMap<>(64, 0.75f, true) {
    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
      return size() > MAX_ENTRIES;
    }
  };

  InMemoryPageCache(Clock clock) {
    this.clock = clock;
  }

  @Override
  public synchronized Optional<Page<OpportunityView>> get(String key) {
    Entry entry = entries.get(key);
    if (entry == null) {
      return Optional.empty();
    }
    if (entry.expiresAt() <= clock.millis()) {
      entries.remove(key);
      return Optional.empty();
    }
    return Optional.of(entry.page());
  }

  @Override
  public synchronized void put(String key, Page<OpportunityView> page) {
    entries.put(key, new Entry(clock.millis() + TTL_MILLIS, page));
  }
}
