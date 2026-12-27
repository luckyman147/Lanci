package tn.lanci.marketplace.domain.portfolio;

/** What a portfolio may hold (PF-01): up to 6 images of 5 MB per project, JPEG or PNG, found from the bytes. */
public final class ImageRules {

  public static final int MAX_BYTES = 5 * 1024 * 1024;
  public static final int MAX_PER_PROJECT = 6;
  public static final int MAX_PROJECTS = 30;
  /** Longest side accepted: protects the server from "image bombs" that are small as files but huge decoded. */
  public static final int MAX_SIDE = 8000;
  /** And the total: 8000 x 8000 would take about 256 MB of memory to decode, so a few uploads could stop the service. */
  public static final long MAX_PIXELS = 16_000_000L;
  /** What is stored: longer sides are scaled down to this, which is plenty for a portfolio and keeps files light. */
  public static final int STORED_SIDE = 1600;

  private ImageRules() {}

  /** The real type of the file, whatever its name or declared type says; null when it is not JPEG or PNG. */
  public static String typeOf(byte[] b) {
    if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
      return "image/jpeg";
    }
    if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G' && b[4] == 0x0D
        && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
      return "image/png";
    }
    return null;
  }
}
