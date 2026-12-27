package tn.lanci.marketplace.app.portfolio;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.marketplace.app.port.PortfolioPorts.ImageStorage;
import tn.lanci.marketplace.app.port.PortfolioPorts.ProjectRepository;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.Command;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.MediaLinkView;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ProjectView;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.portfolio.ImageRules;
import tn.lanci.marketplace.domain.portfolio.Project;

/** PF-01, PF-02: a student adds, edits, shows or hides, and deletes their projects. */
@Service
@Transactional
public class PortfolioService {

  private final ProjectRepository projects;
  private final ImageStorage storage;
  private final Clock clock;

  PortfolioService(ProjectRepository projects, ImageStorage storage, Clock clock) {
    this.projects = projects;
    this.storage = storage;
    this.clock = clock;
  }

  public ProjectView create(UUID studentId, Command c) {
    if (projects.countOf(studentId) >= ImageRules.MAX_PROJECTS) {
      throw new MarketException(MarketError.WRONG_STATE, "A portfolio holds up to " + ImageRules.MAX_PROJECTS
          + " projects");
    }
    Project project = Project.create(studentId, c.title(), c.description(), c.link(), c.tags(),
        c.visible() == null || c.visible());
    projects.save(project, clock.instant());
    return view(studentId, project.id());
  }

  public ProjectView edit(UUID studentId, UUID id, Command c) {
    Project project = owned(studentId, id).edit(c.title(), c.description(), c.link(), c.tags());
    projects.save(project, clock.instant());
    return view(studentId, id);
  }

  public ProjectView setVisible(UUID studentId, UUID id, boolean visible) {
    projects.save(owned(studentId, id).withVisibility(visible), clock.instant());
    return view(studentId, id);
  }

  /** An extra link or video on a project: web addresses only, up to {@value Project#MAX_MEDIA} per project. */
  public MediaLinkView addMedia(UUID studentId, UUID projectId, String kind, String url) {
    owned(studentId, projectId);
    Project.MediaDraft media = Project.media(kind, url);
    if (projects.mediaCount(projectId) >= Project.MAX_MEDIA) {
      throw new MarketException(MarketError.WRONG_STATE, "A project holds up to " + Project.MAX_MEDIA + " links");
    }
    UUID id = UUID.randomUUID();
    if (!projects.addMedia(projectId, id, media.kind(), media.url(), clock.instant())) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "This link is already on the project",
          java.util.List.of(new MarketException.FieldIssue("url", "DUPLICATE")));
    }
    return new MediaLinkView(id, media.kind(), media.url());
  }

  public void removeMedia(UUID studentId, UUID projectId, UUID id) {
    owned(studentId, projectId);
    if (!projects.removeMedia(projectId, id)) {
      throw new MarketException(MarketError.NOT_FOUND, "Link not found");
    }
  }

  public void delete(UUID studentId, UUID id) {
    owned(studentId, id);
    projects.delete(id).forEach(storage::delete);
  }

  @Transactional(readOnly = true)
  public List<ProjectView> mine(UUID studentId) {
    return projects.ofStudent(studentId, false);
  }

  /** What anybody else signed in may see: Visible projects only. */
  @Transactional(readOnly = true)
  public List<ProjectView> publicOf(UUID studentId) {
    return projects.ofStudent(studentId, true);
  }

  private Project owned(UUID studentId, UUID id) {
    return projects.findOwned(id, studentId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Project not found"));
  }

  private ProjectView view(UUID studentId, UUID id) {
    return projects.ofStudent(studentId, false).stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
  }
}
