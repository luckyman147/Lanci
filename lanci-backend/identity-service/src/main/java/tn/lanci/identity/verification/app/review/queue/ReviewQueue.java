package tn.lanci.identity.verification.app.review.queue;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.CinVault;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueCounts;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueRow;
import tn.lanci.identity.verification.app.port.VerificationPorts.QueueTab;
import tn.lanci.identity.verification.domain.details.DetailsRules;

/** V-05 / O03: the cases waiting for a decision, oldest first, with the three tab counts. */
@Service
@Transactional(readOnly = true)
public class ReviewQueue {

  public record Page(List<QueueRow> items, QueueCounts counts) {}

  private final CaseRepository cases;
  private final CinVault vault;
  private final Clock clock;

  ReviewQueue(CaseRepository cases, CinVault vault, Clock clock) {
    this.cases = cases;
    this.vault = vault;
    this.clock = clock;
  }

  /** @param search a name fragment, or a full 8-digit CIN (found through its hash, never decrypted) */
  public Page list(QueueTab tab, String search) {
    Instant dayStart = DetailsRules.today(clock.instant()).atStartOfDay(java.time.ZoneId.of("Africa/Tunis"))
        .toInstant().truncatedTo(ChronoUnit.SECONDS);
    String q = search == null ? "" : search.trim();
    boolean isCin = q.matches("\\d{8}");
    return new Page(
        cases.queue(tab, isCin ? "" : q, isCin ? vault.hash(q) : "", dayStart), cases.counts(dayStart));
  }
}
