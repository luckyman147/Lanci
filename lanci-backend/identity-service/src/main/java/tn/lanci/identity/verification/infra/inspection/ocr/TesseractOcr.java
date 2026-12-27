package tn.lanci.identity.verification.infra.inspection.ocr;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrReader;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrText;

/**
 * Reads the text of a card photo with the Tesseract program installed on the same machine, so the picture never
 * leaves our infrastructure. Tesseract runs as its own process: if it hangs or crashes, only that process is
 * lost (it is killed after the time limit). The picture is made grey and no wider than 1800 px first, which is
 * faster and reads better. The temporary file is private, lives for the duration of the call and is deleted in all cases.
 *
 * <p>It never throws and never logs what it read: any problem (not installed, timeout, busy, unreadable
 * picture) answers "no text", and the caller falls back to the human review.
 */
@Component
@ConditionalOnProperty(name = "lanci.verification.ocr.enabled", havingValue = "true")
public class TesseractOcr implements OcrReader {

  private static final Logger LOG = LoggerFactory.getLogger(TesseractOcr.class);
  static final int MAX_WIDTH = 1800;
  private static final int MAX_OUTPUT_BYTES = 64 * 1024;

  /** Runs a command and returns what it printed, or empty when it failed or took too long. */
  @FunctionalInterface
  interface CommandRunner {
    Optional<String> run(List<String> command, long timeoutSeconds);
  }

  private final String program;
  private final String languages;
  private final long timeoutSeconds;
  private final Semaphore slots;
  private final CommandRunner runner;

  @org.springframework.beans.factory.annotation.Autowired
  TesseractOcr(@Value("${lanci.verification.ocr.command:tesseract}") String program,
      @Value("${lanci.verification.ocr.languages:fra+ara+eng}") String languages,
      @Value("${lanci.verification.ocr.timeout-seconds:10}") long timeoutSeconds,
      @Value("${lanci.verification.ocr.max-concurrent:2}") int maxConcurrent) {
    this(program, languages, timeoutSeconds, maxConcurrent, TesseractOcr::runProcess);
  }

  TesseractOcr(String program, String languages, long timeoutSeconds, int maxConcurrent, CommandRunner runner) {
    if (!languages.matches("[a-z_]+(\\+[a-z_]+)*")) {
      throw new IllegalArgumentException("lanci.verification.ocr.languages must look like fra+ara+eng");
    }
    this.program = program;
    this.languages = languages;
    this.timeoutSeconds = timeoutSeconds;
    this.slots = new Semaphore(Math.max(1, maxConcurrent));
    this.runner = runner;
  }

  @Override
  public Optional<OcrText> read(byte[] image) {
    if (!slots.tryAcquire()) {
      LOG.warn("OCR skipped: all readers are busy");
      return Optional.empty();
    }
    Path file = null;
    try {
      byte[] prepared = prepare(image);
      if (prepared == null) {
        return Optional.empty();
      }
      file = Files.createTempFile("lanci-ocr-", ".png");
      Files.write(file, prepared);
      // psm 6: one uniform block of text, which suits a card photo cropped to the card
      List<String> command = List.of(program, file.toString(), "stdout", "-l", languages, "--psm", "6");
      return runner.run(command, timeoutSeconds)
          .map(TesseractOcr::lines)
          .filter(lines -> !lines.isEmpty())
          .map(OcrText::new);
    } catch (IOException | RuntimeException e) {
      LOG.warn("OCR failed: {}", e.getClass().getSimpleName());
      return Optional.empty();
    } finally {
      slots.release();
      if (file != null) {
        try {
          Files.deleteIfExists(file);
        } catch (IOException e) {
          LOG.warn("OCR temporary file could not be deleted");
        }
      }
    }
  }

  /** Grey, at most 1800 px wide, as PNG; null when the bytes are not a picture. */
  static byte[] prepare(byte[] image) throws IOException {
    BufferedImage source = ImageIO.read(new ByteArrayInputStream(image));
    if (source == null) {
      return null;
    }
    int w = Math.min(source.getWidth(), MAX_WIDTH);
    int h = Math.max(1, Math.round(source.getHeight() * (w / (float) source.getWidth())));
    BufferedImage grey = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
    Graphics2D g = grey.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.drawImage(source, 0, 0, w, h, null);
    } finally {
      g.dispose();
    }
    var out = new java.io.ByteArrayOutputStream();
    ImageIO.write(grey, "png", out);
    return out.toByteArray();
  }

  static List<String> lines(String output) {
    return Arrays.stream(output.split("\\R")).map(String::trim).filter(l -> !l.isEmpty()).toList();
  }

  /**
   * The output goes to a private temporary file instead of a pipe, so a program that hangs can never block us
   * while reading: we wait for the time limit, kill it if needed, and only then read the (bounded) file.
   */
  private static Optional<String> runProcess(List<String> command, long timeoutSeconds) {
    Process process = null;
    Path output = null;
    try {
      output = Files.createTempFile("lanci-ocr-out-", ".txt");
      process = new ProcessBuilder(command).redirectOutput(output.toFile())
          .redirectError(ProcessBuilder.Redirect.DISCARD).start();
      process.getOutputStream().close();
      if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS) || process.exitValue() != 0) {
        return Optional.empty();
      }
      try (InputStream in = Files.newInputStream(output)) {
        return Optional.of(new String(in.readNBytes(MAX_OUTPUT_BYTES), StandardCharsets.UTF_8));
      }
    } catch (IOException e) {
      return Optional.empty(); // the program is not installed, or the file could not be written
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    } finally {
      if (process != null && process.isAlive()) {
        process.destroyForcibly();
      }
      if (output != null) {
        try {
          Files.deleteIfExists(output);
        } catch (IOException ignored) {
          // a leftover empty temporary file is harmless
        }
      }
    }
  }
}
