package tn.lanci.identity.verification.app.port;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import tn.lanci.identity.verification.domain.casefile.VerificationCase;
import tn.lanci.identity.verification.domain.cin.SealedCin;
import tn.lanci.identity.verification.domain.document.DocumentKind;
import tn.lanci.identity.verification.domain.document.StoredDocument;

/** What the verification use cases need from the outside world (database, files, keys). */
public final class VerificationPorts {

  private VerificationPorts() {}

  /** One row of the reviewer queue (O03). */
  public record QueueRow(UUID caseId, String studentName, String school, Instant submittedAt,
      boolean escalated, String claimedBy, Instant claimedUntil) {}

  public record QueueCounts(int pending, int escalated, int decidedToday) {}

  public enum QueueTab { PENDING, ESCALATED, DECIDED_TODAY }

  public interface CaseRepository {
    Optional<VerificationCase> findById(UUID id);

    Optional<VerificationCase> findByStudent(UUID studentId);

    /** Throws a VerificationException (CIN_ALREADY_USED) when another account holds the same CIN. */
    void save(VerificationCase verificationCase, Instant now);

    /** True when another student's pending or approved case has this CIN hash. */
    boolean cinHeldByAnother(String cinHash, UUID studentId);

    /** Oldest first. {@code search} is a name fragment, or a CIN hash when it was an 8-digit number. */
    List<QueueRow> queue(QueueTab tab, String nameSearch, String cinHash, Instant dayStart);

    QueueCounts counts(Instant dayStart);

    List<VerificationCase> approvedWithCardExpiringBy(LocalDate day);

    List<VerificationCase> decidedBeforeWithDocuments(Instant cutoff);
  }

  public interface DocumentRepository {
    List<StoredDocument> findByCase(UUID caseId);

    Optional<StoredDocument> find(UUID caseId, DocumentKind kind);

    /** Adds the document, replacing the one of the same kind. */
    void save(StoredDocument document);

    void deleteAll(UUID caseId);
  }

  /** Insert-only trail: review events and every opening of a document (BO-06). */
  public interface AuditTrail {
    void record(UUID caseId, UUID actorId, String action, Map<String, Object> detail, Instant at);

    void documentOpened(UUID caseId, DocumentKind kind, UUID reviewerId, Instant at);
  }

  /** Where encrypted files rest: Cloudinary in production, a folder for local work. */
  public interface DocumentStorage {
    void put(String key, byte[] encrypted);

    byte[] get(String key);

    void delete(String key);
  }

  public record SealedFile(String wrappedKey, byte[] bytes) {}

  /** Encrypts every file with its own key before it leaves the service. */
  public interface DocumentCrypto {
    SealedFile encrypt(byte[] plain);

    byte[] decrypt(String wrappedKey, byte[] encrypted);
  }

  public interface CinVault {
    SealedCin seal(String cin);

    String open(SealedCin sealed);

    /** The keyed hash alone, to search or compare without decrypting anything. */
    String hash(String cin);
  }

  /** The accepted file: its real type, and its bytes with location and camera metadata removed. */
  public record InspectedFile(tn.lanci.identity.verification.domain.document.FileType type, byte[] bytes) {}

  /**
   * The text found on a card photo, line by line. It exists only in memory for the length of one upload: it holds
   * a name and a CIN number, so it is never stored or logged (and its toString hides it).
   */
  public record OcrText(java.util.List<String> lines) {
    public String joined() {
      return String.join("\n", lines);
    }

    @Override
    public String toString() {
      return "OcrText[" + lines.size() + " lines, hidden]";
    }
  }

  /** Reads the text of a picture on our own machines. Empty when nothing could be read for any reason. */
  public interface OcrReader {
    java.util.Optional<OcrText> read(byte[] image);
  }

  /** Size, real type, virus scan, sharpness; throws FILE_REJECTED with a code when refused. */
  public interface FileInspector {
    InspectedFile inspect(byte[] bytes);
  }

  public record Account(UUID id, String email, String firstName, String lastName, String displayName,
      String locale) {}

  /** The identity of a user, read through the auth module's facade. */
  public interface AccountDirectory {
    Account find(UUID userId);
  }
}
