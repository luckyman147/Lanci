package tn.lanci.marketplace.app.opportunity;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.company.CompanyGate;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.app.port.MarketPorts.OpportunityRepository;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.opportunity.Opportunity;
import tn.lanci.marketplace.domain.opportunity.Opportunity.Content;

/** O-01 and O-02: a business posts, edits, pauses, closes and deletes its own opportunities. */
@Service
@Transactional
public class BusinessOpportunities {

  private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

  private final CompanyRepository companies;
  private final CompanyGate gate;
  private final OpportunityRepository opportunities;
  private final Clock clock;

  BusinessOpportunities(CompanyRepository companies, CompanyGate gate, OpportunityRepository opportunities, Clock clock) {
    this.companies = companies;
    this.gate = gate;
    this.opportunities = opportunities;
    this.clock = clock;
  }

  public OpportunityView post(UUID ownerId, Content content) {
    UUID companyId = companyOf(ownerId);
    gate.requireVerified(ownerId); // only a verified business publishes
    Opportunity o = Opportunity.post(companyId, content, today());
    opportunities.save(o, clock.instant());
    return reload(o.id(), companyId);
  }

  public OpportunityView edit(UUID ownerId, UUID id, Content content) {
    return change(ownerId, id, o -> o.edit(content, today()));
  }

  public OpportunityView pause(UUID ownerId, UUID id) { return change(ownerId, id, Opportunity::pause); }

  public OpportunityView resume(UUID ownerId, UUID id) { return change(ownerId, id, Opportunity::resume); }

  public OpportunityView close(UUID ownerId, UUID id) { return change(ownerId, id, Opportunity::close); }

  public void delete(UUID ownerId, UUID id) {
    UUID companyId = companyOf(ownerId);
    Opportunity o = owned(id, companyId);
    o.delete();
    opportunities.save(o, clock.instant());
  }

  @Transactional(readOnly = true)
  public List<OpportunityView> mine(UUID ownerId) {
    return opportunities.ofCompany(companyOf(ownerId));
  }

  @Transactional(readOnly = true)
  public OpportunityView one(UUID ownerId, UUID id) {
    UUID companyId = companyOf(ownerId);
    owned(id, companyId);
    return reload(id, companyId);
  }

  private OpportunityView change(UUID ownerId, UUID id, Consumer<Opportunity> action) {
    UUID companyId = companyOf(ownerId);
    Opportunity o = owned(id, companyId);
    action.accept(o);
    opportunities.save(o, clock.instant());
    return reload(id, companyId);
  }

  private Opportunity owned(UUID id, UUID companyId) {
    return opportunities.findOwned(id, companyId)
        .filter(o -> o.status() != tn.lanci.marketplace.domain.opportunity.status.OpportunityStatus.DELETED)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
  }

  private OpportunityView reload(UUID id, UUID companyId) {
    return opportunities.ofCompany(companyId).stream().filter(v -> v.id().equals(id)).findFirst().orElseThrow();
  }

  private UUID companyOf(UUID ownerId) {
    return companies.findByOwner(ownerId).orElseThrow(() ->
        new MarketException(MarketError.COMPANY_REQUIRED, "Create your company page first")).id();
  }

  private LocalDate today() {
    return LocalDate.now(clock.withZone(TUNIS));
  }
}
