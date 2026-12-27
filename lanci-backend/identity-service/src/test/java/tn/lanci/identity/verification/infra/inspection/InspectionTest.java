package tn.lanci.identity.verification.infra.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.domain.document.FileType;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.infra.inspection.ImageQualityInspector.Verdict;
import tn.lanci.identity.verification.support.TestImages;

class InspectionTest {

  private final ImageQualityInspector quality = new ImageQualityInspector(40);
  private final boolean[] clean = {true};
  private final FileInspection inspection = new FileInspection(file -> clean[0], quality, new ExifStripper());

  private String refusal(byte[] bytes) {
    return org.junit.jupiter.api.Assertions.assertThrows(VerificationException.class, () -> inspection.inspect(bytes))
        .fields().get(0).code();
  }

  @Test
  void aSharpPhotoPasses() {
    assertThat(quality.inspect(TestImages.sharpJpeg(900, 700, 1))).isEqualTo(Verdict.OK);
    assertThat(quality.inspect(TestImages.sharpPng(900, 700))).isEqualTo(Verdict.OK);
  }

  @Test
  void aBlurredPhotoIsRefusedAsTooBlurry() {
    assertThat(quality.inspect(TestImages.blurryJpeg(900, 700))).isEqualTo(Verdict.TOO_BLURRY);
  }

  @Test
  void aSmallPictureIsRefusedBeforeSharpnessIsLookedAt() {
    assertThat(quality.inspect(TestImages.sharpJpeg(500, 400, 1))).isEqualTo(Verdict.LOW_RESOLUTION);
  }

  @Test
  void bytesThatLookLikeAJpegButAreNotOneAreUnreadable() {
    byte[] fake = new byte[2000];
    fake[0] = (byte) 0xFF;
    fake[1] = (byte) 0xD8;
    fake[2] = (byte) 0xFF;
    assertThat(quality.inspect(fake)).isEqualTo(Verdict.UNREADABLE);
  }

  @Test
  void theGateGivesAClearCodeForEveryRefusal() {
    assertThat(refusal(new byte[0])).isEqualTo("FILE_EMPTY");
    assertThat(refusal(new byte[FileType.MAX_BYTES + 1])).isEqualTo("FILE_TOO_LARGE");
    assertThat(refusal("just some text".getBytes(StandardCharsets.UTF_8))).isEqualTo("FILE_TYPE");
    assertThat(refusal(TestImages.blurryJpeg(900, 700))).isEqualTo("TOO_BLURRY");
    assertThat(refusal(TestImages.sharpJpeg(500, 400, 1))).isEqualTo("LOW_RESOLUTION");
    clean[0] = false;
    assertThat(refusal(TestImages.sharpJpeg(900, 700, 1))).isEqualTo("VIRUS_FOUND");
  }

  @Test
  void aRefusalIsAFileRejectedError() {
    assertThatThrownBy(() -> inspection.inspect(new byte[0])).isInstanceOfSatisfying(VerificationException.class,
        e -> assertThat(e.error()).isEqualTo(VerificationError.FILE_REJECTED));
  }

  @Test
  void aPdfIsAcceptedWithoutPictureChecks() {
    byte[] pdf = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    var accepted = inspection.inspect(pdf);
    assertThat(accepted.type()).isEqualTo(FileType.PDF);
    assertThat(accepted.bytes()).isEqualTo(pdf);
  }

  @Test
  void metadataIsRemovedButThePictureStaysReadable() throws Exception {
    byte[] withMetadata = TestImages.withComment(TestImages.sharpJpeg(900, 700, 3), "GPS-36.8065N-10.1815E");
    assertThat(new String(withMetadata, StandardCharsets.ISO_8859_1)).contains("GPS-36.8065N");

    var accepted = inspection.inspect(withMetadata);

    assertThat(new String(accepted.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("GPS-36.8065N");
    var image = ImageIO.read(new ByteArrayInputStream(accepted.bytes()));
    assertThat(image.getWidth()).isEqualTo(900);
    assertThat(image.getHeight()).isEqualTo(700);
  }
}
