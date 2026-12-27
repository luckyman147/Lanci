package tn.lanci.identity.verification.infra.inspection.ocr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.app.port.VerificationPorts.OcrText;

class TesseractOcrTest {

  private static byte[] picture(int w, int h) throws Exception {
    BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.WHITE);
    g.fillRect(0, 0, w, h);
    g.dispose();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  @Test
  void passesAGreyReducedPictureToTheProgramAndReturnsItsLines() throws Exception {
    List<String> seen = new ArrayList<>();
    AtomicReference<BufferedImage> sent = new AtomicReference<>();
    TesseractOcr ocr = new TesseractOcr("tesseract", "fra+ara+eng", 10, 2, (command, timeout) -> {
      seen.addAll(command);
      try {
        sent.set(ImageIO.read(Path.of(command.get(1)).toFile()));
      } catch (Exception e) {
        throw new IllegalStateException(e);
      }
      return Optional.of("REPUBLIQUE TUNISIENNE\n\n  Carte d'identite nationale  \n");
    });

    Optional<OcrText> text = ocr.read(picture(4000, 2500));

    assertThat(text).isPresent();
    assertThat(text.get().lines()).containsExactly("REPUBLIQUE TUNISIENNE", "Carte d'identite nationale");
    assertThat(seen).contains("-l", "fra+ara+eng", "--psm", "6");
    assertThat(sent.get().getWidth()).isEqualTo(TesseractOcr.MAX_WIDTH);
    assertThat(sent.get().getType()).isEqualTo(BufferedImage.TYPE_BYTE_GRAY);
    assertThat(Files.exists(Path.of(seen.get(1)))).as("temporary file removed").isFalse();
  }

  @Test
  void whatWasReadIsNeverShownByToString() {
    OcrText text = new OcrText(List.of("Ben Salah Yosri", "CIN 01234567"));
    assertThat(text.toString()).doesNotContain("Yosri").doesNotContain("01234567");
  }

  @Test
  void aProblemOfAnyKindMeansNoTextAndNeverAnException() throws Exception {
    byte[] card = picture(800, 500);
    assertThat(new TesseractOcr("t", "fra", 5, 1, (c, t) -> Optional.empty()).read(card)).isEmpty();
    assertThat(new TesseractOcr("t", "fra", 5, 1, (c, t) -> Optional.of("  \n \n")).read(card)).isEmpty();
    assertThat(new TesseractOcr("t", "fra", 5, 1, (c, t) -> {
      throw new IllegalStateException("boom");
    }).read(card)).isEmpty();
    assertThat(new TesseractOcr("t", "fra", 5, 1, (c, t) -> Optional.of("x")).read("not a picture".getBytes())).isEmpty();
  }

  @Test
  void whenAllReadersAreBusyTheNextOneSkipsInsteadOfWaiting() throws Exception {
    CountDownLatch inside = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    TesseractOcr ocr = new TesseractOcr("t", "fra", 5, 1, (command, timeout) -> {
      inside.countDown();
      try {
        release.await(5, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      return Optional.of("text");
    });
    byte[] card = picture(300, 200);
    Thread first = new Thread(() -> ocr.read(card));
    first.start();
    assertThat(inside.await(5, TimeUnit.SECONDS)).isTrue();

    assertThat(ocr.read(card)).isEmpty();

    release.countDown();
    first.join(5000);
    assertThat(ocr.read(card)).isPresent();
  }

  @Test
  void languagesCannotCarryExtraArguments() {
    assertThatThrownBy(() -> new TesseractOcr("t", "fra --oem 0", 5, 1, (c, t) -> Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aRealProcessThatIsMissingOrFailsGivesNoText() throws Exception {
    // the real runner, with a program that does not exist: the IOException becomes "no text"
    TesseractOcr ocr = new TesseractOcr("definitely-not-installed-ocr", "fra", 2, 1);
    assertThat(ocr.read(picture(300, 200))).isEmpty();
  }
}
