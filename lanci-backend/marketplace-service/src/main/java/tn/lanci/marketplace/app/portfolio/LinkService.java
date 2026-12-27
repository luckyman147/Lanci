package tn.lanci.marketplace.app.portfolio;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.port.PortfolioPorts.LinkRepository;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;
import tn.lanci.marketplace.domain.portfolio.PortfolioLink;

/** A student adds links (portfolio site, videos, projects) to their profile and removes them again. */
@Service
@Transactional
public class LinkService {

  /** What a link looks like to the screens. */
  public record LinkView(UUID id, String kind, String label, String url) {
    static LinkView of(PortfolioLink l) {
      return new LinkView(l.id(), l.kind().name(), l.label(), l.url());
    }
  }

  private final LinkRepository links;
  private final Clock clock;

  LinkService(LinkRepository links, Clock clock) {
    this.links = links;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<LinkView> of(UUID studentId) {
    return links.ofStudent(studentId).stream().map(LinkView::of).toList();
  }

  public LinkView add(UUID studentId, PortfolioLink.Kind kind, String label, String url) {
    PortfolioLink link = PortfolioLink.create(studentId, kind, label, url);
    if (links.countOf(studentId) >= PortfolioLink.MAX_PER_STUDENT) {
      throw new MarketException(MarketError.WRONG_STATE,
          "A profile holds up to " + PortfolioLink.MAX_PER_STUDENT + " links");
    }
    if (!links.add(link, clock.instant())) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "This link is already on your profile",
          List.of(new FieldIssue("url", "DUPLICATE")));
    }
    return LinkView.of(link);
  }

  public void remove(UUID studentId, UUID id) {
    if (!links.remove(studentId, id)) {
      throw new MarketException(MarketError.NOT_FOUND, "Link not found");
    }
  }
}
