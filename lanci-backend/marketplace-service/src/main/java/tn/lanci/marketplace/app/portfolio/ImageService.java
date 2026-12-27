package tn.lanci.marketplace.app.portfolio;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.lanci.platform.image.SafeImage;
import tn.lanci.marketplace.app.port.PortfolioPorts.ImageStorage;
import tn.lanci.marketplace.app.port.PortfolioPorts.ProjectRepository;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.ImageView;
import tn.lanci.marketplace.app.portfolio.PortfolioModels.Served;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;
import tn.lanci.marketplace.domain.portfolio.ImageRules;

/**
 * PF-01: images of a project. A file is accepted only if its bytes really are a JPEG or PNG within the limits;
 * it is then decoded and written again, which removes hidden metadata (GPS position, camera, owner name)
 * before anything is stored.
 */
@Service
@Transactional
public class ImageService {

  public static final String URL = "/api/v1/portfolio/images/";

  private final ProjectRepository projects;
  private final ImageStorage storage;
  private final Clock clock;

  ImageService(ProjectRepository projects, ImageStorage storage, Clock clock) {
    this.projects = projects;
    this.storage = storage;
    this.clock = clock;
  }

  public ImageView add(UUID studentId, UUID projectId, byte[] file) {
    projects.findOwned(projectId, studentId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Project not found"));
    if (projects.imageCount(projectId) >= ImageRules.MAX_PER_PROJECT) {
      throw refused("TOO_MANY_IMAGES");
    }
    SafeImage.Result image = optimise(file);
    UUID id = UUID.randomUUID();
    storage.put(id, image.bytes());
    projects.addImage(projectId, id, image.contentType(), clock.instant());
    return new ImageView(id, URL + id);
  }

  public void remove(UUID studentId, UUID projectId, UUID imageId) {
    projects.findOwned(projectId, studentId)
        .orElseThrow(() -> new MarketException(MarketError.NOT_FOUND, "Project not found"));
    if (!projects.removeImage(projectId, imageId)) {
      throw new MarketException(MarketError.NOT_FOUND, "Image not found");
    }
    storage.delete(imageId);
  }

  @Transactional(readOnly = true)
  public Optional<Served> serve(UUID imageId) {
    return projects.imageType(imageId)
        .flatMap(type -> storage.get(imageId).map(bytes -> new Served(bytes, type)));
  }

  /**
   * Decoded, checked for hidden code, scaled to at most 1600 px and written again as a light JPEG (PNG only for
   * transparency). Hidden metadata does not survive, and the smaller file also uploads to storage faster.
   */
  private static SafeImage.Result optimise(byte[] file) {
    try {
      return SafeImage.process(file, ImageRules.MAX_BYTES, ImageRules.STORED_SIDE, ImageRules.MAX_PIXELS, 0.82f);
    } catch (SafeImage.Refused e) {
      throw refused(e.code());
    }
  }

  private static MarketException refused(String code) {
    return new MarketException(MarketError.VALIDATION_FAILED, "Image refused", List.of(new FieldIssue("file", code)));
  }
}
