package tn.lanci.identity.company;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.identity.inbox.InboxService;
import tn.lanci.identity.verification.app.config.VerificationProperties;
import tn.lanci.identity.verification.app.port.VerificationPorts.Account;
import tn.lanci.identity.verification.app.port.VerificationPorts.AccountDirectory;
import tn.lanci.identity.verification.app.port.VerificationPorts.AuditTrail;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentCrypto;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;
import tn.lanci.identity.verification.app.port.VerificationPorts.FileInspector;
import tn.lanci.identity.verification.app.port.VerificationPorts.InspectedFile;
import tn.lanci.identity.verification.app.port.VerificationPorts.SealedFile;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;
import tn.lanci.platform.outbox.Outbox;

/**
 * Verification of a business: it gives its legal details and two documents, a reviewer decides, and an approval holds
 * for a year. Documents are inspected, encrypted with their own key and deleted 30 days after the decision.
 */
@Service
@Transactional
public class CompanyVerificationService {

  public static final String DECIDED_EVENT = "company.verification-decided";
  static final Set<String> KINDS = Set.of("REGISTRY_EXTRACT", "REPRESENTATIVE_ID");
  static final Set<String> REASONS =
      Set.of("UNREADABLE", "EXPIRED_DOCUMENT", "NAME_MISMATCH", "MISSING_DOCUMENT", "NOT_REGISTERED", "SUSPECTED_FRAUD", "OTHER");
  private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

  // ---- what the screens receive ----
  public record DocView(String kind, String fileName, long sizeBytes) {}

  public record DetailsView(String legalName, String taxId, String registryNumber, String representativeName) {}

  public record ConsentView(String version, Instant acceptedAt) {}

  public record DecisionView(String reasonCode, String note, Instant decidedAt) {}

  /** The business's own view; the same shape as the student's where it can be. */
  public record StatusView(String status, int attempt, String currentPrivacyVersion, DetailsView details,
      List<DocView> documents, ConsentView consent, Instant submittedAt, DecisionView decision, Instant validUntil) {}

  public record Row(UUID id, String legalName, String taxId, Instant submittedAt) {}

  public record Queue(List<Row> rows, int pending, int decidedToday) {}

  public record CaseView(UUID id, String status, int attempt, Instant submittedAt, DetailsView details,
      List<DocView> documents, String ownerEmail) {}

  public record OpenedFile(String contentType, String fileName, byte[] bytes) {}

  private final CompanyStore store;
  private final FileInspector inspector;
  private final DocumentCrypto crypto;
  private final DocumentStorage storage;
  private final AuditTrail audit;
  private final AccountDirectory accounts;
  private final InboxService inbox;
  private final Outbox outbox;
  private final VerificationProperties props;
  private final Clock clock;

  @SuppressWarnings("java:S107")
  CompanyVerificationService(CompanyStore store, FileInspector inspector, DocumentCrypto crypto, DocumentStorage storage,
      AuditTrail audit, AccountDirectory accounts, InboxService inbox, Outbox outbox, VerificationProperties props,
      Clock clock) {
    this.store = store;
    this.inspector = inspector;
    this.crypto = crypto;
    this.storage = storage;
    this.audit = audit;
    this.accounts = accounts;
    this.inbox = inbox;
    this.outbox = outbox;
    this.props = props;
    this.clock = clock;
  }

  // ---- the business ----

  @Transactional(readOnly = true)
  public StatusView status(UUID owner) {
    return store.findByOwner(owner).map(this::view).orElseGet(() ->
        new StatusView("NOT_STARTED", 0, props.privacyVersion(), null, List.of(), null, null, null, null));
  }

  public StatusView saveDetails(UUID owner, String legalName, String taxId, String registryNumber, String representative) {
    CompanyRules.Details details = CompanyRules.check(legalName, taxId, registryNumber, representative);
    Instant now = clock.instant();
    CompanyCase c = store.findByOwner(owner).orElseGet(() -> CompanyCase.start(owner, details, now));
    c.changeDetails(details);
    store.save(c, now);
    return view(c);
  }

  public StatusView acceptConsent(UUID owner, String version) {
    CompanyCase c = mine(owner);
    if (!props.privacyVersion().equals(version)) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "That notice is out of date",
          List.of(new FieldIssue("version", "NOT_CURRENT")));
    }
    Instant now = clock.instant();
    c.accept(version, now);
    store.save(c, now);
    return view(c);
  }

  public StatusView upload(UUID owner, String kind, String fileName, byte[] bytes) {
    if (!KINDS.contains(kind)) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "Unknown document",
          List.of(new FieldIssue("kind", "UNKNOWN")));
    }
    CompanyCase c = mine(owner);
    c.requireDraft();
    if (c.consentVersion == null) {
      throw new VerificationException(VerificationError.CONSENT_REQUIRED, "Accept the privacy notice first");
    }
    InspectedFile inspected = inspector.inspect(bytes);
    SealedFile sealed = crypto.encrypt(inspected.bytes());
    String key = c.id + "/" + UUID.randomUUID();
    storage.put(key, sealed.bytes());
    Instant now = clock.instant();
    var previous = store.document(c.id, kind);
    try {
      store.saveDocument(new CompanyStore.Doc(UUID.randomUUID(), c.id, kind, cleanName(fileName, inspected),
          inspected.type().contentType(), inspected.bytes().length, key, sealed.wrappedKey(), now));
    } catch (RuntimeException e) {
      storage.delete(key);
      throw e;
    }
    previous.ifPresent(old -> storage.delete(old.storageKey()));
    audit.record(c.id, owner, "COMPANY_DOCUMENT_UPLOADED", Map.of("kind", kind), now);
    return view(c);
  }

  public StatusView submit(UUID owner) {
    CompanyCase c = mine(owner);
    c.requireDraft();
    List<FieldIssue> missing = new java.util.ArrayList<>();
    if (c.details == null) {
      missing.add(new FieldIssue("details", "REQUIRED"));
    }
    if (c.consentVersion == null) {
      missing.add(new FieldIssue("consent", "REQUIRED"));
    }
    Set<String> have = new java.util.HashSet<>();
    store.documents(c.id).forEach(d -> have.add(d.kind()));
    KINDS.stream().filter(k -> !have.contains(k)).forEach(k -> missing.add(new FieldIssue(k, "REQUIRED")));
    if (!missing.isEmpty()) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "Something is missing", missing);
    }
    Instant now = clock.instant();
    c.submit(now);
    store.save(c, now);
    audit.record(c.id, owner, "COMPANY_SUBMITTED", Map.of("attempt", c.attempt), now);
    return view(c);
  }

  /** After a rejection: a new attempt with the same details; the old documents are removed. */
  public StatusView restart(UUID owner) {
    CompanyCase c = mine(owner);
    c.restart();
    removeDocuments(c.id);
    store.save(c, clock.instant());
    return view(c);
  }

  // ---- the reviewer ----

  @Transactional(readOnly = true)
  public Queue queue(boolean decidedToday) {
    Instant dayStart = LocalDate.now(clock.withZone(TUNIS)).atStartOfDay(TUNIS).toInstant();
    List<Row> rows = (decidedToday ? store.queue(null, dayStart) : store.queue("PENDING", null)).stream()
        .map(r -> new Row(r.id(), r.legalName(), r.taxId(), r.submittedAt())).toList();
    return new Queue(rows, store.queue("PENDING", null).size(), store.queue(null, dayStart).size());
  }

  @Transactional(readOnly = true)
  public CaseView detail(UUID id) {
    CompanyCase c = find(id);
    Account owner = accounts.find(c.ownerId);
    return new CaseView(c.id, c.status.name(), c.attempt, c.submittedAt, details(c), docs(c), owner.email());
  }

  /** The only way a document leaves storage: decrypted here, and every opening goes in the trail. */
  public OpenedFile open(UUID id, String kind, UUID reviewer) {
    CompanyCase c = find(id);
    var doc = store.document(c.id, kind).orElseThrow(() ->
        new VerificationException(VerificationError.NOT_FOUND, "Document not found"));
    byte[] plain = crypto.decrypt(doc.wrappedKey(), storage.get(doc.storageKey()));
    audit.record(c.id, reviewer, "COMPANY_DOCUMENT_OPENED", Map.of("kind", kind), clock.instant());
    return new OpenedFile(doc.contentType(), doc.fileName(), plain);
  }

  public void approve(UUID id, UUID reviewer) {
    CompanyCase c = find(id);
    Instant now = clock.instant();
    c.approve(reviewer, now);
    store.save(c, now);
    audit.record(c.id, reviewer, "COMPANY_APPROVED", Map.of(), now);
    announce(c, "APPROVED", null);
  }

  public void reject(UUID id, UUID reviewer, String reason, String note) {
    if (reason == null || !REASONS.contains(reason)) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "A reason is required",
          List.of(new FieldIssue("reason", "REQUIRED")));
    }
    CompanyCase c = find(id);
    Instant now = clock.instant();
    c.reject(reviewer, reason, note == null || note.isBlank() ? null : note.trim(), now);
    store.save(c, now);
    audit.record(c.id, reviewer, "COMPANY_REJECTED", Map.of("reason", reason), now);
    announce(c, "REJECTED", reason);
  }

  // ---- the nightly clean-up ----

  /** Deletes the documents of cases decided more than the retention period ago. */
  public int purge() {
    Instant cutoff = clock.instant().minus(Duration.ofDays(props.retentionDays()));
    List<UUID> cases = store.decidedBeforeWithDocuments(cutoff);
    cases.forEach(this::removeDocuments);
    return cases.size();
  }

  // ---- helpers ----

  private void announce(CompanyCase c, String decision, String reason) {
    Account owner = accounts.find(c.ownerId);
    Map<String, Object> data = new HashMap<>();
    data.put("ownerId", c.ownerId.toString());
    data.put("decision", decision);
    data.put("legalName", c.details.legalName());
    data.put("email", owner.email());
    data.put("firstName", owner.firstName());
    data.put("locale", owner.locale());
    if (c.validUntil != null) {
      data.put("validUntil", c.validUntil.toString());
    }
    if (reason != null) {
      data.put("reason", reason);
    }
    outbox.append(DECIDED_EVENT, data, Map.of());
    inbox.add(c.ownerId, "VERIFICATION", "COMPANY_VERIFICATION_" + decision, Map.of("legalName", c.details.legalName()), null);
  }

  private void removeDocuments(UUID caseId) {
    store.documents(caseId).forEach(d -> storage.delete(d.storageKey()));
    store.deleteDocuments(caseId);
  }

  private CompanyCase mine(UUID owner) {
    return store.findByOwner(owner).orElseThrow(() ->
        new VerificationException(VerificationError.WRONG_STATE, "Fill in your company details first"));
  }

  private CompanyCase find(UUID id) {
    return store.findById(id).orElseThrow(() -> new VerificationException(VerificationError.NOT_FOUND, "Case not found"));
  }

  private StatusView view(CompanyCase c) {
    DecisionView decision = c.decidedAt == null ? null : new DecisionView(c.rejectReason, c.reviewerNote, c.decidedAt);
    return new StatusView(c.status.name(), c.attempt, props.privacyVersion(), details(c), docs(c),
        c.consentVersion == null ? null : new ConsentView(c.consentVersion, c.consentAt), c.submittedAt, decision,
        c.validUntil);
  }

  private DetailsView details(CompanyCase c) {
    return c.details == null ? null : new DetailsView(c.details.legalName(), c.details.taxId(),
        c.details.registryNumber(), c.details.representativeName());
  }

  private List<DocView> docs(CompanyCase c) {
    return store.documents(c.id).stream().map(d -> new DocView(d.kind(), d.fileName(), d.sizeBytes())).toList();
  }

  /** Only for showing the name back; it never takes part in the storage path. */
  private static String cleanName(String raw, InspectedFile file) {
    String base = raw == null ? "" : raw.replaceAll("[\\\\/]", "_").replaceAll("[\\p{Cntrl}]", "").trim();
    if (base.isEmpty()) {
      base = "document." + file.type().extension();
    }
    return base.length() > 100 ? base.substring(base.length() - 100) : base;
  }
}
