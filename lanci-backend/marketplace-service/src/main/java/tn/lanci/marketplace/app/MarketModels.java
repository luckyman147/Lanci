package tn.lanci.marketplace.app;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.domain.opportunity.WorkMode;

/** Read models and search input of the marketplace. */
public final class MarketModels {

  private MarketModels() {}

  public record CompanyView(UUID id, String name, String sector, String city, String description, String website,
      boolean verified) {}

  /**
   * An opportunity as people read it. {@code applicants} is filled only for the business that owns it;
   * the company is shown by name, sector and city, never by owner.
   */
  public record OpportunityView(UUID id, String title, String description, String type, String mode, String city,
      Integer budgetMin, Integer budgetMax, LocalDate deadline, String status, String moderation, UUID companyId, String companyName,
      String companySector, boolean companyVerified, Integer applicants, String myApplication, Instant createdAt) {}

  public record Page<T>(List<T> items, int total, int page, int size) {}

  /** What a visitor or student searches for (O-04). Empty fields do not filter. */
  public record Search(String text, String city, OpportunityType type, WorkMode mode, int page, int size,
      LocalDate today) {}

  /** The student's own view of an application (P-02). */
  public record MyApplicationView(UUID id, UUID opportunityId, String opportunityTitle, String companyName,
      String status, String message, Instant createdAt, Integer offerPrice, boolean hasCv) {}

  /** The business's view of an applicant (P-03). */
  public record ApplicantView(UUID id, UUID studentId, String studentName, String school, String fieldOfStudy, String message,
      String status, Instant createdAt, Integer offerPrice, boolean hasCv, String cvFileName) {}
}
