package tn.lanci.marketplace.app.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.job.JobRepository.Job;
import tn.lanci.marketplace.app.job.JobRepository.PublicReview;
import tn.lanci.marketplace.app.job.JobRepository.Review;
import tn.lanci.marketplace.app.port.MarketPorts.CompanyRepository;
import tn.lanci.marketplace.app.settings.PlatformSettings;
import tn.lanci.marketplace.domain.application.JobRules;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;

/**
 * Each side of a completed job may review the other once (1 to 5 stars and a short comment). A review stays private
 * until the other side has written too, or for 14 days at most, so nobody writes in answer to a rating.
 */
@Service
@Transactional
public class ReviewService {

  /** The public face of a person: the average and what people wrote. */
  public record Reviews(double average, int count, List<PublicReview> items) {}

  private final JobRepository jobs;
  private final CompanyRepository companies;
  private final PlatformSettings settings;
  private final Clock clock;

  ReviewService(JobRepository jobs, CompanyRepository companies, PlatformSettings settings, Clock clock) {
    this.jobs = jobs;
    this.settings = settings;
    this.companies = companies;
    this.clock = clock;
  }

  public void write(UUID user, UUID applicationId, Integer stars, String comment) {
    Job job = jobs.find(applicationId).filter(j -> j.has(user))
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Job not found"));
    JobRules.requireCompleted(job.status());
    int cleanStars = JobRules.cleanStars(stars);
    String cleanComment = JobRules.cleanComment(comment);
    String role = user.equals(job.studentId()) ? "STUDENT" : "BUSINESS";
    boolean saved = jobs.insertReview(new Review(UUID.randomUUID(), applicationId, user, job.otherThan(user), role,
        cleanStars, cleanComment, clock.instant()));
    if (!saved) {
      throw new MarketException(MarketError.WRONG_STATE, "You already reviewed this job");
    }
  }

  @Transactional(readOnly = true)
  public Reviews ofStudent(UUID studentId) {
    return summary(studentId);
  }

  @Transactional(readOnly = true)
  public Reviews ofCompany(UUID companyId) {
    UUID owner = companies.ownerOf(companyId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Company not found"));
    return summary(owner);
  }

  private Reviews summary(UUID subject) {
    Instant cutoff = clock.instant().minus(Duration.ofDays(settings.reviewsPublicAfterDays()));
    List<PublicReview> items = jobs.publicAbout(subject, cutoff);
    double average = items.stream().mapToInt(PublicReview::stars).average().orElse(0);
    return new Reviews(Math.round(average * 10) / 10.0, items.size(), items);
  }
}
