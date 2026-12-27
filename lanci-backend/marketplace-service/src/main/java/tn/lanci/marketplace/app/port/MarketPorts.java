package tn.lanci.marketplace.app.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.marketplace.app.MarketModels.ApplicantView;
import tn.lanci.marketplace.app.MarketModels.MyApplicationView;
import tn.lanci.marketplace.app.MarketModels.OpportunityView;
import tn.lanci.marketplace.app.MarketModels.Page;
import tn.lanci.marketplace.app.MarketModels.Search;
import tn.lanci.marketplace.domain.application.Application;
import tn.lanci.marketplace.domain.company.Company;
import tn.lanci.marketplace.domain.opportunity.Opportunity;

/** What the use cases need from storage and from identity-service. */
public final class MarketPorts {

  private MarketPorts() {}

  public interface CompanyRepository {
    Optional<Company> findByOwner(UUID ownerId);

    /** The user who owns this company page (the person to tell about its applications). */
    Optional<UUID> ownerOf(UUID companyId);

    /** When this owner's company page was created. */
    Optional<Instant> createdAt(UUID ownerId);

    void save(Company company, Instant now);
  }

  /** Which business owners identity-service verified, and until when. */
  public interface CompanyStandingRepository {
    Optional<Instant> verifiedUntil(UUID ownerId);

    void verify(UUID ownerId, Instant until, Instant now);

    void clear(UUID ownerId);
  }

  public interface OpportunityRepository {
    /** Only an opportunity of this company: a business never reaches another business's. */
    Optional<Opportunity> findOwned(UUID id, UUID companyId);

    Optional<Opportunity> find(UUID id);

    void save(Opportunity opportunity, Instant now);

    /** Active, not past its deadline, newest first. */
    Page<OpportunityView> search(Search search);

    /** One active opportunity for reading; {@code studentId} adds the student's own application status. */
    Optional<OpportunityView> detail(UUID id, UUID studentId);

    List<OpportunityView> ofCompany(UUID companyId);
  }

  public interface ApplicationRepository {
    void save(Application application, Instant now);

    /** Throws MarketException ALREADY_APPLIED when the student already applied here. */
    void insert(Application application, Instant now);

    /** The price the student asks (TND) and the id of the CV copy the application keeps; either may be null. */
    void attachDetails(UUID applicationId, Integer offerPrice, UUID cvId, String cvFileName);

    /** The CV copy of an application of this company: {id of the copy, file name}. */
    Optional<CvRef> cvOf(UUID applicationId, UUID companyId);

    /** Reference to the CV copy an application keeps. */
    record CvRef(UUID fileId, String fileName) {}

    /** An application to an opportunity of this company. */
    Optional<Application> findForCompany(UUID applicationId, UUID companyId);

    List<MyApplicationView> ofStudent(UUID studentId);

    List<ApplicantView> applicants(UUID opportunityId);

    /** The business opened the list: everything still SENT becomes SEEN. */
    void markSeen(UUID opportunityId, Instant now);
  }

  /**
   * A counter per kind of data that goes up whenever that data changes (cache versioning). The database raises
   * it with a trigger in the same transaction as the change, so there is nothing to call and nothing to forget.
   */
  public interface CacheVersions {
    long current(String name);
  }

  /** Answers of the public opportunity list, kept for a short while under a key that contains the version. */
  public interface PageCache {
    Optional<Page<OpportunityView>> get(String key);

    void put(String key, Page<OpportunityView> page);
  }

  /** Verified-student facts, asked of identity-service at the moment they are needed. */
  public record Standing(boolean verified, String fullName, String school, String fieldOfStudy) {}

  public interface StudentDirectory {
    Standing standing(UUID studentId);
  }
}
