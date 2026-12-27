package tn.lanci.marketplace.app.opportunity;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.MarketModels.Search;
import tn.lanci.marketplace.app.port.MarketPorts.CacheVersions;
import tn.lanci.marketplace.app.port.MarketPorts.OpportunityRepository;
import tn.lanci.marketplace.app.port.MarketPorts.PageCache;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.domain.opportunity.WorkMode;

/** O-03, O-04, O-06: browse, search and read active opportunities. */
@Service
@Transactional(readOnly = true)
public class BrowseOpportunities {

  static final int MAX_PAGE_SIZE = 50;

  /** The name of the version that goes up whenever an opportunity (or its company) changes. */
  public static final String VERSION = "opportunities";

  private final OpportunityRepository opportunities;
  private final CacheVersions versions;
  private final PageCache cache;
  private final Clock clock;

  BrowseOpportunities(OpportunityRepository opportunities, CacheVersions versions, PageCache cache, Clock clock) {
    this.opportunities = opportunities;
    this.versions = versions;
    this.cache = cache;
    this.clock = clock;
  }

  /**
   * The validator of the public list right now (HTTP ETag). It changes when any opportunity changes and when
   * the day changes (a deadline passes at midnight), so a client holding an older copy is always told.
   */
  public String etag() {
    return "W/\"" + VERSION + "-v" + versions.current(VERSION) + "-" + today() + "\"";
  }

  /** The cached answer when the data has not changed since it was stored; otherwise a fresh search. */
  public Page<OpportunityView> search(String text, String city, OpportunityType type, WorkMode mode, int page, int size) {
    Search search = new Search(blank(text), blank(city), type, mode, Math.max(0, page),
        Math.min(Math.max(1, size), MAX_PAGE_SIZE), today());
    String key = String.join("\u001f", "v" + versions.current(VERSION), search.today().toString(), search.text(),
        search.city(), String.valueOf(search.type()), String.valueOf(search.mode()), String.valueOf(search.page()),
        String.valueOf(search.size()));
    return cache.get(key).orElseGet(() -> {
      Page<OpportunityView> fresh = opportunities.search(search);
      cache.put(key, fresh);
      return fresh;
    });
  }

  /** A student passes their id to see their own application status on the page. */
  public OpportunityView detail(UUID id, UUID studentId) {
    return opportunities.detail(id, studentId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
  }

  private static String blank(String value) {
    return value == null ? "" : value.trim();
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(ZoneId.of("Africa/Tunis")));
  }
}
