package tn.lanci.platform.image;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * The one way an uploaded picture is accepted: it is decoded, checked, made smaller and written again from its
 * pixels. Whatever else the file carried (metadata, a script hidden after the image, an archive glued to it) does
 * not survive, and the stored file is much lighter than the original, which also makes the upload to storage faster.
 *
 * <ul>
 *   <li>refused when it is not a JPEG or PNG by its first bytes, is too large, or cannot be decoded;
 *   <li>refused when its bytes contain markers of code (script tags, PHP, shell, an archive header): a real photo
 *       never does, so this is a signal worth stopping on even though re-encoding would remove it anyway;
 *   <li>scaled down so the longest side is at most {@code maxSide}; never enlarged;
 *   <li>written as PNG when it has transparency, otherwise as a progressive JPEG.
 * </ul>
 */
public final class SafeImage {

  /** A picture that was refused; {@code code} is a stable word the API can show next to the file field. */
  public static final class Refused extends RuntimeException {
    private final String code;

    Refused(String code) {
      super("Image refused: " + code);
      this.code = code;
    }

    public String code() {
      return code;
    }
  }

  /** The picture as it will be stored. */
  public record Result(byte[] bytes, String contentType, int width, int height) {}

  /** Strings searched for in the uploaded bytes (never executed or evaluated: they are only looked for). */
  private static final List<String> CODE_MARKERS = List.of(
      "<?php", "<script", "<svg", "<html", "<iframe", "<%@", "javascript:", "eval(", "powershell", "/bin/sh", "cmd.exe");

  private SafeImage() {}

  /**
   * @param maxBytes   the largest upload accepted, in bytes
   * @param maxSide    the longest side kept, in pixels (larger pictures are scaled down)
   * @param maxPixels  the most pixels the original may have (protects the memory of the server)
   * @param jpegQuality 0 to 1, used when the picture is written as JPEG
   */
  public static Result process(byte[] file, int maxBytes, int maxSide, long maxPixels, float jpegQuality) {
    if (file == null || file.length == 0) {
      throw new Refused("FILE_REQUIRED");
    }
    if (file.length > maxBytes) {
      throw new Refused("FILE_TOO_LARGE");
    }
    if (!isJpegOrPng(file)) {
      throw new Refused("FILE_TYPE");
    }
    if (carriesCode(file)) {
      throw new Refused("FILE_SUSPICIOUS");
    }
    BufferedImage image = decode(file, maxPixels);
    BufferedImage fitted = fit(image, maxSide);
    boolean transparent = fitted.getColorModel().hasAlpha() && hasTransparentPixel(fitted);
    try {
      return transparent ? png(fitted) : jpeg(fitted, jpegQuality);
    } catch (IOException e) {
      throw new Refused("FILE_TYPE");
    }
  }

  static boolean isJpegOrPng(byte[] b) {
    boolean jpeg = b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    boolean png = b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
        && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
    return jpeg || png;
  }

  /** Text markers of code, and the header of a zip archive (a file glued behind the picture). */
  static boolean carriesCode(byte[] file) {
    String text = new String(file, StandardCharsets.ISO_8859_1).toLowerCase(java.util.Locale.ROOT);
    for (String marker : CODE_MARKERS) {
      if (text.contains(marker)) {
        return true;
      }
    }
    for (int i = 0; i + 3 < file.length; i++) {
      if (file[i] == 'P' && file[i + 1] == 'K' && file[i + 2] == 3 && file[i + 3] == 4) {
        return true;
      }
    }
    return false;
  }

  private static BufferedImage decode(byte[] file, long maxPixels) {
    try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(file))) {
      Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
      if (!readers.hasNext()) {
        throw new Refused("FILE_TYPE");
      }
      ImageReader reader = readers.next();
      try {
        reader.setInput(in);
        if ((long) reader.getWidth(0) * reader.getHeight(0) > maxPixels) {
          throw new Refused("IMAGE_TOO_LARGE");
        }
        BufferedImage image = reader.read(0);
        if (image == null) {
          throw new Refused("FILE_TYPE");
        }
        return image;
      } finally {
        reader.dispose();
      }
    } catch (IOException | RuntimeException e) {
      if (e instanceof Refused refused) {
        throw refused;
      }
      throw new Refused("FILE_TYPE");
    }
  }

  /** Halves in steps while far too large (sharper than one big jump), then one last exact step. */
  private static BufferedImage fit(BufferedImage source, int maxSide) {
    BufferedImage current = source;
    while (Math.max(current.getWidth(), current.getHeight()) > maxSide) {
      int longest = Math.max(current.getWidth(), current.getHeight());
      double scale = Math.max((double) maxSide / longest, 0.5);
      int w = Math.max(1, (int) Math.round(current.getWidth() * scale));
      int h = Math.max(1, (int) Math.round(current.getHeight() * scale));
      current = scaled(current, w, h);
    }
    return current;
  }

  private static BufferedImage scaled(BufferedImage source, int w, int h) {
    BufferedImage out = new BufferedImage(w, h, source.getColorModel().hasAlpha()
        ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(source, 0, 0, w, h, null);
    } finally {
      g.dispose();
    }
    return out;
  }

  private static boolean hasTransparentPixel(BufferedImage image) {
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        if ((image.getRGB(x, y) >>> 24) != 0xFF) {
          return true;
        }
      }
    }
    return false;
  }

  private static Result png(BufferedImage image) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    if (!ImageIO.write(image, "png", out)) {
      throw new Refused("FILE_TYPE");
    }
    return new Result(out.toByteArray(), "image/png", image.getWidth(), image.getHeight());
  }

  private static Result jpeg(BufferedImage image, float quality) throws IOException {
    BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = rgb.createGraphics();
    try {
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
      g.drawImage(image, 0, 0, null);
    } finally {
      g.dispose();
    }
    ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
    try {
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionQuality(quality);
      param.setProgressiveMode(ImageWriteParam.MODE_DEFAULT);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
        writer.setOutput(stream);
        writer.write(null, new IIOImage(rgb, null, null), param);
      }
      return new Result(out.toByteArray(), "image/jpeg", rgb.getWidth(), rgb.getHeight());
    } finally {
      writer.dispose();
    }
  }
}
