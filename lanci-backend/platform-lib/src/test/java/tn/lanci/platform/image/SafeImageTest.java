package tn.lanci.platform.image;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SafeImageTest {

  private static final int MAX_BYTES = 5 * 1024 * 1024;

  private static byte[] picture(int w, int h, int type, String format) throws Exception {
    BufferedImage image = new BufferedImage(w, h, type);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.ORANGE);
    g.fillRect(0, 0, w / 2, h);
    g.setColor(Color.BLUE);
    g.fillOval(w / 4, h / 4, w / 2, h / 2);
    g.dispose();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, format, out);
    return out.toByteArray();
  }

  private static byte[] glued(byte[] image, String tail) {
    byte[] extra = tail.getBytes(StandardCharsets.ISO_8859_1);
    byte[] all = new byte[image.length + extra.length];
    System.arraycopy(image, 0, all, 0, image.length);
    System.arraycopy(extra, 0, all, image.length, extra.length);
    return all;
  }

  private static SafeImage.Result run(byte[] file) {
    return SafeImage.process(file, MAX_BYTES, 1600, 16_000_000L, 0.82f);
  }

  @Test
  void aBigPictureIsScaledDownAndStoredAsAJpegThatIsFarSmaller() throws Exception {
    byte[] original = picture(4000, 3000, BufferedImage.TYPE_INT_RGB, "png");
    SafeImage.Result result = run(original);

    assertThat(result.contentType()).isEqualTo("image/jpeg");
    assertThat(Math.max(result.width(), result.height())).isEqualTo(1600);
    assertThat(result.bytes().length).isLessThan(original.length);
    BufferedImage back = ImageIO.read(new ByteArrayInputStream(result.bytes()));
    assertThat(back.getWidth()).isEqualTo(result.width());
  }

  @Test
  void aSmallPictureIsNeverEnlarged() throws Exception {
    SafeImage.Result result = run(picture(300, 200, BufferedImage.TYPE_INT_RGB, "jpg"));
    assertThat(result.width()).isEqualTo(300);
    assertThat(result.height()).isEqualTo(200);
  }

  @Test
  void transparencyIsKeptAsPng() throws Exception {
    BufferedImage image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.setColor(Color.RED);
    g.fillOval(10, 10, 60, 60);
    g.dispose();
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);

    assertThat(run(out.toByteArray()).contentType()).isEqualTo("image/png");
  }

  @Test
  void anOpaquePngBecomesAJpeg() throws Exception {
    assertThat(run(picture(200, 200, BufferedImage.TYPE_INT_ARGB, "png")).contentType()).isEqualTo("image/png");
    assertThat(run(picture(200, 200, BufferedImage.TYPE_INT_RGB, "png")).contentType()).isEqualTo("image/jpeg");
  }

  @Test
  void codeHiddenAfterTheImageIsRefused() throws Exception {
    byte[] image = picture(100, 100, BufferedImage.TYPE_INT_RGB, "jpg");
    for (String tail : new String[] {"<?php system($_GET['c']); ?>", "<script>alert(1)</script>",
        "<SVG onload=alert(1)>", "PK\u0003\u0004 archive"}) {
      assertThatThrownBy(() -> run(glued(image, tail))).isInstanceOf(SafeImage.Refused.class)
          .extracting(e -> ((SafeImage.Refused) e).code()).isEqualTo("FILE_SUSPICIOUS");
    }
  }

  @Test
  void aNormalPictureIsNotMistakenForCode() throws Exception {
    assertThat(SafeImage.carriesCode(picture(800, 600, BufferedImage.TYPE_INT_RGB, "jpg"))).isFalse();
  }

  @Test
  void filesThatAreNotJpegOrPngOrAreBrokenOrTooBigAreRefused() throws Exception {
    assertThatThrownBy(() -> run("GIF89a......".getBytes(StandardCharsets.ISO_8859_1))).hasMessageContaining("FILE_TYPE");
    assertThatThrownBy(() -> run(new byte[0])).hasMessageContaining("FILE_REQUIRED");
    byte[] truncated = picture(300, 300, BufferedImage.TYPE_INT_RGB, "png");
    assertThatThrownBy(() -> run(java.util.Arrays.copyOf(truncated, 40))).isInstanceOf(SafeImage.Refused.class);
    assertThatThrownBy(() -> SafeImage.process(truncated, 100, 1600, 16_000_000L, 0.8f)).hasMessageContaining("FILE_TOO_LARGE");
    assertThatThrownBy(() -> SafeImage.process(truncated, MAX_BYTES, 1600, 1000L, 0.8f)).hasMessageContaining("IMAGE_TOO_LARGE");
  }
}
