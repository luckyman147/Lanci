package tn.lanci.identity.verification.infra.inspection;

import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.FileInspector;
import tn.lanci.identity.verification.app.port.VerificationPorts.InspectedFile;
import tn.lanci.identity.verification.domain.document.FileType;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;
import tn.lanci.identity.verification.infra.inspection.ImageQualityInspector.Verdict;
import tn.lanci.identity.verification.infra.inspection.virus.VirusScanner;

/** V-01, V-02, V-04: every upload passes the same gate, and the refusal always says why. */
@Component
public class FileInspection implements FileInspector {

  private final VirusScanner scanner;
  private final ImageQualityInspector quality;
  private final ExifStripper stripper;

  FileInspection(VirusScanner scanner, ImageQualityInspector quality, ExifStripper stripper) {
    this.scanner = scanner;
    this.quality = quality;
    this.stripper = stripper;
  }

  @Override
  public InspectedFile inspect(byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw refuse("FILE_EMPTY");
    }
    if (bytes.length > FileType.MAX_BYTES) {
      throw refuse("FILE_TOO_LARGE");
    }
    FileType type = FileType.sniff(Arrays.copyOf(bytes, 16)).orElseThrow(() -> refuse("FILE_TYPE"));
    if (!scanner.isClean(bytes)) {
      throw refuse("VIRUS_FOUND");
    }
    if (type.isImage()) {
      Verdict verdict = quality.inspect(bytes);
      switch (verdict) {
        case OK -> { }
        case TOO_BLURRY -> throw refuse("TOO_BLURRY");
        case LOW_RESOLUTION -> throw refuse("LOW_RESOLUTION");
        default -> throw refuse("FILE_UNREADABLE");
      }
    }
    return new InspectedFile(type, stripper.strip(bytes, type));
  }

  private static VerificationException refuse(String code) {
    return new VerificationException(VerificationError.FILE_REJECTED, "The file was refused: " + code,
        List.of(new FieldIssue("file", code)));
  }
}
