package tn.lanci.marketplace.app.moderation;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Storage of reports and of the moderation state of opportunities; the stats the back office shows. */
public interface ModerationRepository {

  /** An opportunity with its company and the person who owns it. */
  record Target(UUID opportunityId, String title, UUID companyId, UUID businessOwnerId, String moderation) {}

  record QueueRow(UUID opportunityId, String title, String companyName, String moderation, int openReports,
      int totalReports, Instant lastReportAt, List<String> reasons) {}

  record QueuePage(List<QueueRow> items, int total, int page, int size) {}

  record ReportRow(String reason, String details, String status, Instant createdAt) {}

  record Detail(UUID opportunityId, String title, String description, String type, String mode, String city,
      Integer budgetMin, Integer budgetMax, String status, String moderation, String moderationReason,
      String companyName, String companySector, List<ReportRow> reports) {}

  record DayCount(String day, long count) {}

  record Stats(Map<String, Long> opportunitiesByStatus, Map<String, Long> opportunitiesByModeration,
      Map<String, Long> applicationsByStatus, long companies, long suspendedCompanies, long jobsCompleted,
      double averageRating, long reviews, long openReports, List<DayCount> applicationsPerDay) {}

  Optional<Target> target(UUID opportunityId);

  /** Visible to the public: moderation VISIBLE and the company not suspended. */
  boolean isPublic(UUID opportunityId);

  /** False when this person already reported this opportunity. */
  boolean insertReport(UUID id, UUID opportunityId, UUID reporterId, String reason, String details, Instant at);

  QueuePage queue(boolean openOnly, int page, int size);

  Optional<Detail> detail(UUID opportunityId);

  int openReports(UUID opportunityId);

  void setModeration(UUID opportunityId, String moderation, String reason);

  void closeReports(UUID opportunityId, String status, UUID decidedBy, Instant at);

  void setCompanySuspended(UUID ownerId, boolean suspended);

  Stats stats();
}
