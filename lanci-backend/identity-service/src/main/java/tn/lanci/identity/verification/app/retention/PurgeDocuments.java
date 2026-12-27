package tn.lanci.identity.verification.app.retention;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.verification.app.config.VerificationProperties;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.CaseRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentRepository;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;

/** V-09: identity documents are deleted 30 days after the decision; only the result is kept. */
@Service
public class PurgeDocuments {

  private static final Logger LOG = LoggerFactory.getLogger(PurgeDocuments.class);

  private final CaseRepository cases;
  private final DocumentRepository documents;
  private final DocumentStorage storage;
  private final AuditTrail audit;
  private final VerificationProperties props;
  private final Clock clock;

  @SuppressWarnings("java:S107")
  PurgeDocuments(CaseRepository cases, DocumentRepository documents, DocumentStorage storage,
      AuditTrail audit, VerificationProperties props, Clock clock) {
    this.cases = cases;
    this.documents = documents;
    this.storage = storage;
    this.audit = audit;
    this.props = props;
    this.clock = clock;
  }

  /** @return how many cases had their documents removed */
  @Transactional
  public int execute() {
    Instant now = clock.instant();
    var due = cases.decidedBeforeWithDocuments(now.minus(Duration.ofDays(props.retentionDays())));
    for (var c : due) {
      var docs = documents.findByCase(c.id());
      docs.forEach(d -> storage.delete(d.storageKey()));
      documents.deleteAll(c.id());
      audit.record(c.id(), c.studentId(), "DOCUMENTS_PURGED", Map.of("count", docs.size()), now);
    }
    if (!due.isEmpty()) {
      LOG.info("Purged identity documents of {} decided cases", due.size());
    }
    return due.size();
  }
}
