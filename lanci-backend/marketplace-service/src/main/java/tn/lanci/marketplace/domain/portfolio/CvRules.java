package tn.lanci.marketplace.domain.portfolio;

import java.util.regex.Pattern;

/** What a CV file must be: a real PDF within the size limit, with a harmless name. */
public final class CvRules {

  public static final int MAX_BYTES = 5 * 1024 * 1024;
  public static final String TYPE = "application/pdf";
  public static final int MAX_OFFER = 1_000_000;

  private static final Pattern UNSAFE = Pattern.compile("[^\\p{L}\\p{N} ._-]");

  private CvRules() {}

  /** The real type of the file, whatever its name says: a PDF starts with "%PDF-". */
  public static boolean isPdf(byte[] b) {
    return b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-';
  }

  /** A name safe to show and to put in a download header: letters, digits, space, dot, dash, underscore. */
  public static String safeName(String original) {
    String base = original == null ? "" : original.replace('\\', '/');
    base = base.substring(base.lastIndexOf('/') + 1);
    base = UNSAFE.matcher(base).replaceAll("").trim();
    if (base.isEmpty()) {
      base = "cv.pdf";
    }
    if (!base.toLowerCase().endsWith(".pdf")) {
      base = base + ".pdf";
    }
    return base.length() > 80 ? base.substring(base.length() - 80) : base;
  }
}
