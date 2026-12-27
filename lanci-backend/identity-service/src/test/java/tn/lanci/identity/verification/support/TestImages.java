package tn.lanci.identity.verification.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;
import javax.imageio.ImageIO;

/** Pictures made in memory, so tests need no files: a sharp one, a blurred one, a small one. */
public final class TestImages {

  private TestImages() {}

  /** High-contrast blocks everywhere, like printed text on a card: edges all over. */
  public static byte[] sharpJpeg(int width, int height, long seed) {
    return encode(blocks(width, height, seed), "jpg");
  }

  public static byte[] sharpPng(int width, int height) {
    return encode(blocks(width, height, 7), "png");
  }

  /** A smooth gradient: what a photo out of focus looks like to an edge detector. */
  public static byte[] blurryJpeg(int width, int height) {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = image.createGraphics();
    g.setPaint(new GradientPaint(0, 0, new Color(40, 90, 200), width, height, new Color(220, 230, 250)));
    g.fillRect(0, 0, width, height);
    g.dispose();
    return encode(image, "jpg");
  }

  /** Inserts a JPEG comment segment right after the start marker, like camera metadata would be. */
  public static byte[] withComment(byte[] jpeg, String comment) {
    byte[] text = comment.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(jpeg, 0, 2);
    out.write(0xFF);
    out.write(0xFE);
    out.write((text.length + 2) >> 8);
    out.write((text.length + 2) & 0xFF);
    out.write(text, 0, text.length);
    out.write(jpeg, 2, jpeg.length - 2);
    return out.toByteArray();
  }

  private static BufferedImage blocks(int width, int height, long seed) {
    Random random = new Random(seed);
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < height; y += 3) {
      for (int x = 0; x < width; x += 3) {
        int value = random.nextBoolean() ? 0xFFFFFF : 0x101010;
        for (int dy = 0; dy < 3 && y + dy < height; dy++) {
          for (int dx = 0; dx < 3 && x + dx < width; dx++) {
            image.setRGB(x + dx, y + dy, value);
          }
        }
      }
    }
    return image;
  }

  private static byte[] encode(BufferedImage image, String format) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      ImageIO.write(image, format, out);
      return out.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
