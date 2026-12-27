package tn.lanci.identity.verification.infra.inspection;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Looks at the picture itself: it must decode, be big enough to read, and be sharp (V-04). Sharpness
 * is the variance of the Laplacian: a blurred photo has almost no edges, so the variance is small.
 */
@Component
public class ImageQualityInspector {

  public enum Verdict { OK, UNREADABLE, TOO_LARGE_IMAGE, LOW_RESOLUTION, TOO_BLURRY }

  private static final long MAX_PIXELS = 20_000_000L;
  private static final int MIN_SHORT_SIDE = 600;
  private static final int ANALYSIS_WIDTH = 1000;

  private final double minSharpness;

  ImageQualityInspector(@Value("${lanci.verification.min-sharpness:40}") double minSharpness) {
    this.minSharpness = minSharpness;
  }

  public Verdict inspect(byte[] bytes) {
    try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      var readers = ImageIO.getImageReaders(in);
      if (!readers.hasNext()) {
        return Verdict.UNREADABLE;
      }
      ImageReader reader = readers.next();
      try {
        reader.setInput(in);
        long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
        if (pixels > MAX_PIXELS) {
          return Verdict.TOO_LARGE_IMAGE;
        }
        if (Math.min(reader.getWidth(0), reader.getHeight(0)) < MIN_SHORT_SIDE) {
          return Verdict.LOW_RESOLUTION;
        }
        return sharpness(reader.read(0)) < minSharpness ? Verdict.TOO_BLURRY : Verdict.OK;
      } finally {
        reader.dispose();
      }
    } catch (IOException | RuntimeException e) {
      return Verdict.UNREADABLE;
    }
  }

  /** Variance of the Laplacian of a grey copy no wider than {@value #ANALYSIS_WIDTH} pixels. */
  static double sharpness(BufferedImage source) {
    int step = Math.max(1, source.getWidth() / ANALYSIS_WIDTH);
    int w = source.getWidth() / step;
    int h = source.getHeight() / step;
    double[][] grey = new double[h][w];
    for (int y = 0; y < h; y++) {
      for (int x = 0; x < w; x++) {
        int rgb = source.getRGB(x * step, y * step);
        grey[y][x] = 0.299 * ((rgb >> 16) & 0xFF) + 0.587 * ((rgb >> 8) & 0xFF) + 0.114 * (rgb & 0xFF);
      }
    }
    double sum = 0;
    double sumSquares = 0;
    long n = 0;
    for (int y = 1; y < h - 1; y++) {
      for (int x = 1; x < w - 1; x++) {
        double laplacian = grey[y - 1][x] + grey[y + 1][x] + grey[y][x - 1] + grey[y][x + 1] - 4 * grey[y][x];
        sum += laplacian;
        sumSquares += laplacian * laplacian;
        n++;
      }
    }
    return n == 0 ? 0 : sumSquares / n - (sum / n) * (sum / n);
  }
}
