package tn.lanci.identity.verification.domain.document;

import java.util.Optional;

/** The real type of an uploaded file, found from its first bytes, never from its name. */
public enum FileType {
  JPEG("image/jpeg", "jpg"),
  PNG("image/png", "png"),
  PDF("application/pdf", "pdf");

  public static final int MAX_BYTES = 5 * 1024 * 1024;

  private final String contentType;
  private final String extension;

  FileType(String contentType, String extension) {
    this.contentType = contentType;
    this.extension = extension;
  }

  public String contentType() { return contentType; }

  public String extension() { return extension; }

  public boolean isImage() { return this != PDF; }

  public static Optional<FileType> sniff(byte[] head) {
    if (head.length >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
      return Optional.of(JPEG);
    }
    if (head.length >= 8 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') {
      return Optional.of(PNG);
    }
    if (head.length >= 5 && head[0] == '%' && head[1] == 'P' && head[2] == 'D' && head[3] == 'F' && head[4] == '-') {
      return Optional.of(PDF);
    }
    return Optional.empty();
  }
}
