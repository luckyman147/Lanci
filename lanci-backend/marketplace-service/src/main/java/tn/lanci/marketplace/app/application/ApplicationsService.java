package tn.lanci.marketplace.app.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tn.lanci.marketplace.domain.company.Company;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.outbox.Outbox;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.MarketModels.ApplicantView;
import tn.lanci.marketplace.app.MarketModels.MyApplicationView;
import tn.lanci.marketplace.app.port.MarketPorts.ApplicationRepository;
import tn.lanci.marketplace.app.port.MarketPorts.ApplicationRepository.CvRef;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.app.portfolio.CvService;
import tn.lanci.marketplace.app.port.MarketPorts.OpportunityRepository;
import tn.lanci.marketplace.domain.application.ApplicationStatus;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;

/** P-02 for students (track) and P-03 for businesses (see applicants, shortlist, accept, decline). */
@Service
@Transactional
public class ApplicationsService {

  private final ApplicationRepository applications;
  private final OpportunityRepository opportunities;
  private final CompanyRepository companies;
  private final CvService cvs;
  private final Outbox outbox;
  private final Clock clock;

  ApplicationsService(ApplicationRepository applications, OpportunityRepository opportunities,
      CompanyRepository companies, CvService cvs, Outbox outbox, Clock clock) {
    this.applications = applications;
    this.opportunities = opportunities;
    this.companies = companies;
    this.cvs = cvs;
    this.outbox = outbox;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<MyApplicationView> ofStudent(UUID studentId) {
    return applications.ofStudent(studentId);
  }

  /** Opening the list is what turns "sent" into "seen" for the students. */
  public List<ApplicantView> applicants(UUID ownerId, UUID opportunityId) {
    UUID companyId = companyOf(ownerId);
    opportunities.findOwned(opportunityId, companyId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
    applications.markSeen(opportunityId, clock.instant());
    return applications.applicants(opportunityId);
  }

  /** The CV a candidate attached: only the business that owns the opportunity can read it. */
  @Transactional(readOnly = true)
  public CandidateCv cv(UUID ownerId, UUID applicationId) {
    CvRef ref = applications.cvOf(applicationId, companyOf(ownerId))
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "No CV attached to this application"));
    byte[] bytes = cvs.read(ref.fileId())
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "The CV file is no longer available"));
    return new CandidateCv(bytes, ref.fileName());
  }

  /** A CV ready to be sent to the business. */
  public record CandidateCv(byte[] bytes, String fileName) {}

  public void answer(UUID ownerId, UUID applicationId, ApplicationStatus answer) {
    var company = company(ownerId);
    var application = applications.findForCompany(applicationId, company.id())
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Application not found"));
    application.answer(answer);
    applications.save(application, clock.instant());
    if (answer == ApplicationStatus.ACCEPTED) {
      // same transaction: the student is told about every acceptance that exists, and the chat opens
      String title = opportunities.find(application.opportunityId()).map(o -> o.content().title()).orElse("");
      outbox.append(DomainEvent.APPLICATION_ACCEPTED, Map.of("applicationId", applicationId.toString(),
          "studentUserId", application.applicant().studentId().toString(), "opportunityTitle", title,
          "businessName", company.name()), null);
    }
  }

  private UUID companyOf(UUID ownerId) {
    return company(ownerId).id();
  }

  private Company company(UUID ownerId) {
    return companies.findByOwner(ownerId).orElseThrow(() ->
        new MarketException(MarketError.COMPANY_REQUIRED, "Create your company page first"));
  }
}
