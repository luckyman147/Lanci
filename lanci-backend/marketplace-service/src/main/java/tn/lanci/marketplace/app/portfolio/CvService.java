package tn.lanci.marketplace.app.portfolio;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tn.lanci.marketplace.app.port.PortfolioPorts.CvRepository;
import tn.lanci.marketplace.app.port.PortfolioPorts.CvStorage;
import tn.lanci.marketplace.app.port.PortfolioPorts.StudentCv;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;
import tn.lanci.marketplace.domain.portfolio.CvRules;

/**
 * A student keeps one CV (PDF) on their profile. Only the real content type counts (the file must start like a
 * PDF), the name is cleaned, and the file is never reachable by an address: it is read through this service.
 */
@Service
public class CvService {

  private final CvRepository cvs;
  private final CvStorage storage;
  private final Clock clock;

  CvService(CvRepository cvs, CvStorage storage, Clock clock) {
    this.cvs = cvs;
    this.storage = storage;
    this.clock = clock;
  }

  public Optional<StudentCv> mine(UUID studentId) {
    return cvs.find(studentId);
  }

  public StudentCv upload(UUID studentId, String fileName, byte[] file) {
    if (file.length == 0 || file.length > CvRules.MAX_BYTES) {
      throw refused(file.length == 0 ? "FILE_REQUIRED" : "FILE_TOO_LARGE");
    }
    if (!CvRules.isPdf(file)) {
      throw refused("FILE_TYPE");
    }
    StudentCv cv = new StudentCv(UUID.randomUUID(), CvRules.safeName(fileName), file.length, clock.instant());
    storage.put(cv.id(), file);
    try {
      cvs.replace(studentId, cv).ifPresent(storage::delete);
    } catch (RuntimeException e) {
      storage.delete(cv.id());
      throw e;
    }
    return cv;
  }

  /** The student's own CV file, to read it again. */
  public Optional<StoredFile> file(UUID studentId) {
    return cvs.find(studentId).flatMap(cv -> storage.get(cv.id()).map(bytes -> new StoredFile(cv.fileName(), bytes)));
  }

  public void remove(UUID studentId) {
    cvs.remove(studentId).ifPresent(storage::delete);
  }

  /** A copy of the file under a new id: what an application keeps, so later changes do not touch it. */
  public Optional<Snapshot> snapshot(UUID studentId) {
    return cvs.find(studentId).flatMap(cv -> storage.get(cv.id()).map(bytes -> {
      UUID copy = UUID.randomUUID();
      storage.put(copy, bytes);
      return new Snapshot(copy, cv.fileName());
    }));
  }

  public void discard(UUID fileId) {
    storage.delete(fileId);
  }

  public Optional<byte[]> read(UUID fileId) {
    return storage.get(fileId);
  }

  public record StoredFile(String fileName, byte[] bytes) {}

  /** The copy kept by an application. */
  public record Snapshot(UUID fileId, String fileName) {}

  private static MarketException refused(String code) {
    return new MarketException(MarketError.VALIDATION_FAILED, "CV refused", List.of(new FieldIssue("file", code)));
  }
}
