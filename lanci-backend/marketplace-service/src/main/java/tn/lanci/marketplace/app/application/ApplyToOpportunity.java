package tn.lanci.marketplace.app.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.outbox.Outbox;
import tn.lanci.marketplace.app.moderation.ModerationRepository;
import tn.lanci.marketplace.app.portfolio.CvService;
import tn.lanci.marketplace.app.port.MarketPorts.ApplicationRepository;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.app.port.MarketPorts.OpportunityRepository;
import tn.lanci.marketplace.app.port.MarketPorts.Standing;
import tn.lanci.marketplace.app.port.MarketPorts.StudentDirectory;
import tn.lanci.marketplace.domain.application.Application;
import tn.lanci.marketplace.domain.application.Application.Applicant;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;
import tn.lanci.marketplace.domain.portfolio.CvRules;

/**
 * P-01 and V-07: only a verified student can apply, and "verified" is asked of identity-service now, never
 * remembered. A business therefore only ever receives applications from approved students.
 */
@Service
public class ApplyToOpportunity {

  private final OpportunityRepository opportunities;
  private final ApplicationRepository applications;
  private final StudentDirectory students;
  private final CompanyRepository companies;
  private final CvService cvs;
  private final ModerationRepository moderation;
  private final Outbox outbox;
  private final TransactionTemplate tx;
  private final Clock clock;

  ApplyToOpportunity(OpportunityRepository opportunities, ApplicationRepository applications,
      StudentDirectory students, CompanyRepository companies, CvService cvs, ModerationRepository moderation,
      Outbox outbox, TransactionTemplate tx, Clock clock) {
    this.moderation = moderation;
    this.opportunities = opportunities;
    this.applications = applications;
    this.students = students;
    this.companies = companies;
    this.cvs = cvs;
    this.outbox = outbox;
    this.tx = tx;
    this.clock = clock;
  }

  /**
   * The call to identity-service and the copy of the CV happen outside any database transaction.
   *
   * @param offerPrice what the student asks, in TND (optional)
   * @param attachCv whether to attach the CV kept on the profile (nothing is attached if there is none)
   */
  public UUID execute(UUID studentId, UUID opportunityId, String message, Integer offerPrice, boolean attachCv) {
    if (offerPrice != null && (offerPrice < 0 || offerPrice > CvRules.MAX_OFFER)) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "The price is not valid",
          List.of(new FieldIssue("offerPrice", "OUT_OF_RANGE")));
    }
    Standing standing = students.standing(studentId);
    if (!standing.verified()) {
      throw new MarketException(MarketError.STUDENT_NOT_VERIFIED, "Verify your student status to apply");
    }
    var snapshot = attachCv ? cvs.snapshot(studentId) : java.util.Optional.<CvService.Snapshot>empty();
    try {
      return tx.execute(status -> save(studentId, opportunityId, message, standing, offerPrice, snapshot.orElse(null)));
    } catch (RuntimeException e) {
      // nothing was saved (already applied, closed, invalid message...): the copy of the CV is not needed
      snapshot.ifPresent(copy -> cvs.discard(copy.fileId()));
      throw e;
    }
  }

  private UUID save(UUID studentId, UUID opportunityId, String message, Standing standing, Integer offerPrice,
      CvService.Snapshot cv) {
    var opportunity = opportunities.find(opportunityId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Opportunity not found"));
    LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("Africa/Tunis")));
    if (!opportunity.acceptsApplications(today) || !moderation.isPublic(opportunityId)) {
      throw new MarketException(MarketError.OPPORTUNITY_CLOSED, "This opportunity no longer takes applications");
    }
    Application application = Application.send(opportunityId,
        new Applicant(studentId, standing.fullName(), standing.school(), standing.fieldOfStudy()), message);
    applications.insert(application, clock.instant());
    applications.attachDetails(application.id(), offerPrice, cv == null ? null : cv.fileId(),
        cv == null ? null : cv.fileName());
    // same transaction as the insert: the business is told about every application that exists, and only those
    companies.ownerOf(opportunity.companyId()).ifPresent(owner -> outbox.append(DomainEvent.APPLICATION_RECEIVED,
        Map.of("applicationId", application.id().toString(), "opportunityId", opportunityId.toString(),
            "opportunityTitle", opportunity.content().title(), "businessUserId", owner.toString(),
            "applicantName", standing.fullName() == null ? "" : standing.fullName()), null));
    return application.id();
  }
}
