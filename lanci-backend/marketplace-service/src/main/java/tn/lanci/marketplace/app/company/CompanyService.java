package tn.lanci.marketplace.app.company;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.MarketModels.CompanyView;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.domain.company.Company;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;

/** B-01: a business reads and saves its company page. */
@Service
@Transactional
public class CompanyService {

  /** What a business types. */
  public record Command(String name, String sector, String city, String description, String website) {}

  private final CompanyRepository companies;
  private final CompanyGate gate;
  private final Clock clock;

  CompanyService(CompanyRepository companies, CompanyGate gate, Clock clock) {
    this.companies = companies;
    this.gate = gate;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public CompanyView mine(UUID ownerId) {
    return view(companies.findByOwner(ownerId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "No company page yet")));
  }

  public CompanyView save(UUID ownerId, Command c) {
    Company company = companies.findByOwner(ownerId)
        .map(existing -> existing.edit(c.name(), c.sector(), c.city(), c.description(), c.website()))
        .orElseGet(() -> Company.create(ownerId, c.name(), c.sector(), c.city(), c.description(), c.website()));
    companies.save(company, clock.instant());
    return view(company);
  }

  private CompanyView view(Company c) {
    return new CompanyView(c.id(), c.name(), c.sector(), c.city(), c.description(), c.website(), gate.verified(c.ownerId()));
  }
}
