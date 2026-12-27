package tn.lanci.marketplace.app.job;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.marketplace.domain.application.ApplicationStatus;

/** Storage of the job after the acceptance (delivery) and of the reviews of a completed job. */
public interface JobRepository {

  record Delivery(String note, String link, Instant deliveredAt, String changesNote, Instant changesAt) {}

  /** An accepted application seen as a job: the two people, the titles and where it stands. */
  record Job(UUID applicationId, UUID studentId, UUID businessOwnerId, String studentName, String businessName,
      String opportunityTitle, ApplicationStatus status, Delivery delivery) {

    public boolean has(UUID user) {
      return user.equals(studentId) || user.equals(businessOwnerId);
    }

    public UUID otherThan(UUID user) {
      return user.equals(studentId) ? businessOwnerId : studentId;
    }
  }

  record Review(UUID id, UUID applicationId, UUID authorId, UUID subjectId, String authorRole, int stars,
      String comment, Instant createdAt) {}

  /** A review as the public reads it. */
  record PublicReview(int stars, String comment, String authorName, String authorRole, String opportunityTitle,
      Instant createdAt) {}

  Optional<Job> find(UUID applicationId);

  void setStatus(UUID applicationId, ApplicationStatus status, Instant now);

  void saveDelivery(UUID applicationId, String note, String link, Instant now);

  void saveChangeRequest(UUID applicationId, String note, Instant now);

  /** False when this author already reviewed this job. */
  boolean insertReview(Review review);

  List<Review> reviewsOf(UUID applicationId);

  /** Reviews about a person that are public now: both sides wrote, or {@code olderThan} has passed. */
  List<PublicReview> publicAbout(UUID subjectId, Instant olderThan);
}
