package tn.lanci.marketplace.app.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ProjectView;
import tn.lanci.marketplace.domain.portfolio.PortfolioLink;
import tn.lanci.marketplace.domain.portfolio.Project;

/** What the portfolio use cases need from storage. */
public final class PortfolioPorts {

  private PortfolioPorts() {}

  public interface LinkRepository {
    /** Oldest first, as the student added them. */
    List<PortfolioLink> ofStudent(UUID studentId);

    /** False when this student already has this address. */
    boolean add(PortfolioLink link, Instant now);

    /** False when there is no such link of this student. */
    boolean remove(UUID studentId, UUID id);

    int countOf(UUID studentId);
  }

  public interface ProjectRepository {
    void save(Project project, Instant now);

    /** Only a project of this student: nobody reaches another student's. */
    Optional<Project> findOwned(UUID id, UUID studentId);

    /** Removes the project and its image rows; returns the ids of the images so their files can be removed too. */
    List<UUID> delete(UUID id);

    int countOf(UUID studentId);

    /** Newest first, each with its images in order; {@code visibleOnly} is what everybody else may see. */
    List<ProjectView> ofStudent(UUID studentId, boolean visibleOnly);

    int imageCount(UUID projectId);

    int mediaCount(UUID projectId);

    /** False when the project already has this address. */
    boolean addMedia(UUID projectId, UUID id, String kind, String url, Instant now);

    /** False when the project has no such link. */
    boolean removeMedia(UUID projectId, UUID id);

    void addImage(UUID projectId, UUID imageId, String contentType, Instant now);

    /** False when the project has no such image. */
    boolean removeImage(UUID projectId, UUID imageId);

    Optional<String> imageType(UUID imageId);
  }

  /** Where image files rest: a folder in development, Cloudinary in production (a later adapter). */
  public interface ImageStorage {
    void put(UUID id, byte[] bytes);

    Optional<byte[]> get(UUID id);

    void delete(UUID id);
  }

  /** The CV a student keeps on their profile (one per student). */
  public record StudentCv(UUID id, String fileName, int sizeBytes, Instant uploadedAt) {}

  public interface CvRepository {
    Optional<StudentCv> find(UUID studentId);

    /** Replaces the student's CV; returns the id of the file that was replaced, so it can be deleted. */
    Optional<UUID> replace(UUID studentId, StudentCv cv);

    /** Returns the id of the removed file. */
    Optional<UUID> remove(UUID studentId);
  }

  /**
   * Where CV files rest. A CV is personal, so there is never a public address: files are read only through the
   * service, after it checked who is asking.
   */
  public interface CvStorage {
    void put(UUID id, byte[] bytes);

    Optional<byte[]> get(UUID id);

    void delete(UUID id);
  }
}
