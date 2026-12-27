package tn.lanci.marketplace.app.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.job.JobRepository.Delivery;
import tn.lanci.marketplace.app.job.JobRepository.Job;
import tn.lanci.marketplace.app.job.JobRepository.Review;
import tn.lanci.marketplace.app.settings.PlatformSettings;
import tn.lanci.marketplace.domain.application.ApplicationStatus;
import tn.lanci.marketplace.domain.application.JobRules;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.outbox.Outbox;

/**
 * The job after the acceptance: the student delivers, the business confirms or sends it back. Only the two people
 * of the application can see or act on it; anyone else gets "not found". Each step tells the other side by an event
 * written in the same transaction.
 */
@Service
@Transactional
public class JobService {

  /** What the screen needs: where the job stands, the delivery, and the reviews each side may see. */
  public record JobView(UUID applicationId, ApplicationStatus status, String opportunityTitle, String studentName,
      String businessName, boolean iAmStudent, Delivery delivery, ReviewView myReview, ReviewView theirReview) {}

  public record ReviewView(int stars, String comment, Instant createdAt) {}

  private final JobRepository jobs;
  private final Outbox outbox;
  private final PlatformSettings settings;
  private final Clock clock;

  JobService(JobRepository jobs, Outbox outbox, PlatformSettings settings, Clock clock) {
    this.jobs = jobs;
    this.settings = settings;
    this.outbox = outbox;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public JobView view(UUID user, UUID applicationId) {
    Job job = participant(user, applicationId);
    if (!job.status().chatOpen()) {
      throw notFound(); // no job before the acceptance
    }
    Instant now = clock.instant();
    var reviews = jobs.reviewsOf(applicationId);
    Review mine = reviews.stream().filter(r -> r.authorId().equals(user)).findFirst().orElse(null);
    Review theirs = reviews.stream().filter(r -> !r.authorId().equals(user)).findFirst().orElse(null);
    // the other side's review is shown once I have written mine, or when it is old enough to be public
    boolean theirsVisible = theirs != null
        && (mine != null || theirs.createdAt().isBefore(now.minus(Duration.ofDays(settings.reviewsPublicAfterDays()))));
    return new JobView(applicationId, job.status(), job.opportunityTitle(), job.studentName(), job.businessName(),
        user.equals(job.studentId()), job.delivery(), view(mine), theirsVisible ? view(theirs) : null);
  }

  public void deliver(UUID studentId, UUID applicationId, String note, String link) {
    Job job = participant(studentId, applicationId);
    if (!studentId.equals(job.studentId())) {
      throw notFound();
    }
    ApplicationStatus next = JobRules.afterDelivery(job.status());
    String cleanNote = JobRules.cleanNote(note, "note");
    String cleanLink = JobRules.cleanLink(link);
    Instant now = clock.instant();
    jobs.saveDelivery(applicationId, cleanNote, cleanLink, now);
    jobs.setStatus(applicationId, next, now);
    announce(DomainEvent.JOB_DELIVERED, job, job.businessOwnerId(), job.studentName());
  }

  public void confirm(UUID ownerId, UUID applicationId) {
    Job job = owner(ownerId, applicationId);
    ApplicationStatus next = JobRules.afterConfirmation(job.status());
    jobs.setStatus(applicationId, next, clock.instant());
    announce(DomainEvent.JOB_COMPLETED, job, job.studentId(), job.businessName());
  }

  public void requestChanges(UUID ownerId, UUID applicationId, String note) {
    Job job = owner(ownerId, applicationId);
    ApplicationStatus next = JobRules.afterChangeRequest(job.status());
    Instant now = clock.instant();
    jobs.saveChangeRequest(applicationId, JobRules.cleanNote(note, "note"), now);
    jobs.setStatus(applicationId, next, now);
    announce(DomainEvent.JOB_CHANGES_REQUESTED, job, job.studentId(), job.businessName());
  }

  private void announce(String type, Job job, UUID recipient, String actorName) {
    // names and ids only: the note and the link stay in the app
    outbox.append(type, Map.of("applicationId", job.applicationId().toString(),
        "recipientUserId", recipient.toString(), "actorName", actorName,
        "opportunityTitle", job.opportunityTitle()), null);
  }

  private Job owner(UUID ownerId, UUID applicationId) {
    Job job = participant(ownerId, applicationId);
    if (!ownerId.equals(job.businessOwnerId())) {
      throw notFound();
    }
    return job;
  }

  private Job participant(UUID user, UUID applicationId) {
    return jobs.find(applicationId).filter(j -> j.has(user)).orElseThrow(JobService::notFound);
  }

  private static ReviewView view(Review r) {
    return r == null ? null : new ReviewView(r.stars(), r.comment(), r.createdAt());
  }

  private static MarketException notFound() {
    return new MarketException(MarketError.NOT_FOUND, "Job not found");
  }
}
