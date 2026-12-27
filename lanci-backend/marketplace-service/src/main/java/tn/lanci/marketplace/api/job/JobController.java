package tn.lanci.marketplace.api.job;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.lanci.marketplace.app.job.JobService;
import tn.lanci.marketplace.app.job.JobService.JobView;
import tn.lanci.marketplace.app.job.ReviewService;
import tn.lanci.marketplace.app.job.ReviewService.Reviews;
import tn.lanci.platform.security.permission.Permissions;
import tn.lanci.platform.security.permission.RequiresPermission;

/** The job after the acceptance, and the reviews of it. Everything stays under paths the gateway already routes. */
@RestController
public class JobController {

  record DeliveryRequest(String note, String link) {}

  record NoteRequest(String note) {}

  record ReviewRequest(Integer stars, String comment) {}

  private final JobService jobs;
  private final ReviewService reviews;

  JobController(JobService jobs, ReviewService reviews) {
    this.jobs = jobs;
    this.reviews = reviews;
  }

  private static UUID me(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }

  @GetMapping("/api/v1/applications/{id}/job")
  @RequiresPermission(Permissions.CHAT_OWN_USE)
  public JobView job(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return jobs.view(me(jwt), id);
  }

  @PostMapping("/api/v1/applications/{id}/delivery")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.JOB_OWN_DELIVER)
  public void deliver(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody DeliveryRequest r) {
    jobs.deliver(me(jwt), id, r.note(), r.link());
  }

  @PostMapping("/api/v1/business/applications/{id}/confirm")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.JOB_RECEIVED_DECIDE)
  public void confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    jobs.confirm(me(jwt), id);
  }

  @PostMapping("/api/v1/business/applications/{id}/changes")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.JOB_RECEIVED_DECIDE)
  public void changes(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody NoteRequest r) {
    jobs.requestChanges(me(jwt), id, r.note());
  }

  @PostMapping("/api/v1/applications/{id}/review")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @RequiresPermission(Permissions.REVIEW_OWN_WRITE)
  public void review(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody ReviewRequest r) {
    reviews.write(me(jwt), id, r.stars(), r.comment());
  }

  @GetMapping("/api/v1/reviews/students/{studentId}")
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public Reviews ofStudent(@PathVariable UUID studentId) {
    return reviews.ofStudent(studentId);
  }

  @GetMapping("/api/v1/reviews/companies/{companyId}")
  @RequiresPermission(Permissions.PROFILE_OWN_READ)
  public Reviews ofCompany(@PathVariable UUID companyId) {
    return reviews.ofCompany(companyId);
  }
}
