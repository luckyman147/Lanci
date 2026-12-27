package tn.lanci.marketplace.infra.portfolio;

import static tn.lanci.marketplace.infra.persistence.support.Sql.instant;
import static tn.lanci.marketplace.infra.persistence.support.Sql.ts;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tn.lanci.marketplace.app.port.PortfolioPorts.ProjectRepository;
import tn.lanci.marketplace.app.portfolio.ImageService;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ImageView;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.MediaLinkView;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ProjectView;
import tn.lanci.marketplace.domain.portfolio.Project;

@Repository
public class JdbcProjectRepository implements ProjectRepository {

  private final JdbcClient jdbc;

  JdbcProjectRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Project p, Instant now) {
    jdbc.sql("INSERT INTO projects (id, student_id, title, description, link, tags, visible, created_at, updated_at)"
            + " VALUES (:id, :student, :title, :description, :link, :tags, :visible, :now, :now)"
            + " ON CONFLICT (id) DO UPDATE SET title = EXCLUDED.title, description = EXCLUDED.description,"
            + " link = EXCLUDED.link, tags = EXCLUDED.tags, visible = EXCLUDED.visible,"
            + " updated_at = EXCLUDED.updated_at")
        .param("id", p.id()).param("student", p.studentId()).param("title", p.title())
        .param("description", p.description()).param("link", p.link()).param("tags", String.join(",", p.tags()))
        .param("visible", p.visible()).param("now", ts(now)).update();
  }

  @Override
  public Optional<Project> findOwned(UUID id, UUID studentId) {
    return jdbc.sql("SELECT * FROM projects WHERE id = :id AND student_id = :s").param("id", id).param("s", studentId)
        .query((rs, i) -> new Project(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
            rs.getString("title"), rs.getString("description"), rs.getString("link"), tags(rs.getString("tags")),
            rs.getBoolean("visible")))
        .optional();
  }

  @Override
  public List<UUID> delete(UUID id) {
    List<UUID> images = jdbc.sql("SELECT id FROM project_images WHERE project_id = :p").param("p", id)
        .query(UUID.class).list();
    jdbc.sql("DELETE FROM projects WHERE id = :id").param("id", id).update(); // image rows go with it
    return images;
  }

  @Override
  public int countOf(UUID studentId) {
    return jdbc.sql("SELECT count(*) FROM projects WHERE student_id = :s").param("s", studentId)
        .query(Integer.class).single();
  }

  @Override
  public List<ProjectView> ofStudent(UUID studentId, boolean visibleOnly) {
    Map<UUID, List<ImageView>> images = new HashMap<>();
    jdbc.sql("SELECT i.id, i.project_id FROM project_images i JOIN projects p ON p.id = i.project_id"
            + " WHERE p.student_id = :s ORDER BY i.position").param("s", studentId)
        .query((rs, n) -> {
          UUID image = rs.getObject("id", UUID.class);
          images.computeIfAbsent(rs.getObject("project_id", UUID.class), k -> new java.util.ArrayList<>())
              .add(new ImageView(image, ImageService.URL + image));
          return image;
        }).list();
    Map<UUID, List<MediaLinkView>> media = new HashMap<>();
    jdbc.sql("SELECT l.id, l.project_id, l.kind, l.url FROM project_links l JOIN projects p ON p.id = l.project_id"
            + " WHERE p.student_id = :s ORDER BY l.position").param("s", studentId)
        .query((rs, n) -> {
          media.computeIfAbsent(rs.getObject("project_id", UUID.class), k -> new java.util.ArrayList<>())
              .add(new MediaLinkView(rs.getObject("id", UUID.class), rs.getString("kind"), rs.getString("url")));
          return 0;
        }).list();
    return jdbc.sql("SELECT * FROM projects WHERE student_id = :s" + (visibleOnly ? " AND visible" : "")
            + " ORDER BY created_at DESC, id").param("s", studentId)
        .query((rs, i) -> {
          UUID id = rs.getObject("id", UUID.class);
          return new ProjectView(id, rs.getString("title"), rs.getString("description"), rs.getString("link"),
              tags(rs.getString("tags")), rs.getBoolean("visible"), images.getOrDefault(id, List.of()),
              media.getOrDefault(id, List.of()), instant(rs, "created_at"));
        }).list();
  }

  @Override
  public int imageCount(UUID projectId) {
    return jdbc.sql("SELECT count(*) FROM project_images WHERE project_id = :p").param("p", projectId)
        .query(Integer.class).single();
  }

  @Override
  public int mediaCount(UUID projectId) {
    return jdbc.sql("SELECT count(*) FROM project_links WHERE project_id = :p").param("p", projectId)
        .query(Integer.class).single();
  }

  @Override
  public boolean addMedia(UUID projectId, UUID id, String kind, String url, Instant now) {
    return jdbc.sql("INSERT INTO project_links (id, project_id, kind, url, position, created_at) VALUES"
            + " (:id, :p, :kind, :url, (SELECT coalesce(max(position), 0) + 1 FROM project_links WHERE project_id = :p), :now)"
            + " ON CONFLICT (project_id, url) DO NOTHING")
        .param("id", id).param("p", projectId).param("kind", kind).param("url", url).param("now", ts(now)).update() == 1;
  }

  @Override
  public boolean removeMedia(UUID projectId, UUID id) {
    return jdbc.sql("DELETE FROM project_links WHERE id = :id AND project_id = :p").param("id", id)
        .param("p", projectId).update() > 0;
  }

  @Override
  public void addImage(UUID projectId, UUID imageId, String contentType, Instant now) {
    jdbc.sql("INSERT INTO project_images (id, project_id, content_type, position, created_at) VALUES"
            + " (:id, :p, :type, (SELECT coalesce(max(position), 0) + 1 FROM project_images WHERE project_id = :p), :now)")
        .param("id", imageId).param("p", projectId).param("type", contentType).param("now", ts(now)).update();
  }

  @Override
  public boolean removeImage(UUID projectId, UUID imageId) {
    return jdbc.sql("DELETE FROM project_images WHERE id = :id AND project_id = :p").param("id", imageId)
        .param("p", projectId).update() > 0;
  }

  @Override
  public Optional<String> imageType(UUID imageId) {
    return jdbc.sql("SELECT content_type FROM project_images WHERE id = :id").param("id", imageId)
        .query(String.class).optional();
  }

  private static List<String> tags(String stored) {
    return stored == null || stored.isEmpty() ? List.of() : Arrays.asList(stored.split(","));
  }
}
