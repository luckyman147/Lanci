package tn.lanci.identity.verification.domain.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FileTypeTest {

  @Test
  void theTypeComesFromTheFirstBytesNotFromAName() {
    assertThat(FileType.sniff(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0})).contains(FileType.JPEG);
    assertThat(FileType.sniff(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})).contains(FileType.PNG);
    assertThat(FileType.sniff("%PDF-1.7".getBytes(StandardCharsets.US_ASCII))).contains(FileType.PDF);
  }

  @Test
  void everythingElseIsRefused() {
    assertThat(FileType.sniff("hello world".getBytes(StandardCharsets.US_ASCII))).isEqualTo(Optional.empty());
    assertThat(FileType.sniff("MZ\u0090\u0000".getBytes(StandardCharsets.ISO_8859_1))).isEmpty();
    assertThat(FileType.sniff(new byte[0])).isEmpty();
  }

  @Test
  void onlyPicturesGetTheImageChecks() {
    assertThat(FileType.JPEG.isImage()).isTrue();
    assertThat(FileType.PNG.isImage()).isTrue();
    assertThat(FileType.PDF.isImage()).isFalse();
    assertThat(FileType.MAX_BYTES).isEqualTo(5 * 1024 * 1024);
  }
}
