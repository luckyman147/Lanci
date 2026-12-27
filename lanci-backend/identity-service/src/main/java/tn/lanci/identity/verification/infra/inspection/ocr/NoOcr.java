package tn.lanci.identity.verification.infra.inspection.ocr;

import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrReader;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrText;

/** OCR is off (the default, and in tests): there is never any text, so cards go to the human review as before. */
@Component
@ConditionalOnProperty(name = "lanci.verification.ocr.enabled", havingValue = "false", matchIfMissing = true)
public class NoOcr implements OcrReader {

  @Override
  public Optional<OcrText> read(byte[] image) {
    return Optional.empty();
  }
}
