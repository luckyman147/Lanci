package tn.lanci.identity.verification.infra.storage;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The account read from {@code CLOUDINARY_URL} (cloudinary://key:secret@cloud). The value comes from
 * the environment; it is never logged, and {@link #toString()} hides the secret.
 */
record CloudinaryCredentials(String cloud, String apiKey, String apiSecret) {

  static CloudinaryCredentials parse(String url) {
    if (url == null || !url.startsWith("cloudinary://")) {
      throw new IllegalStateException("lanci.verification.cloudinary-url must look like cloudinary://key:secret@cloud");
    }
    URI uri = URI.create(url);
    String[] userInfo = String.valueOf(uri.getUserInfo()).split(":", 2);
    if (userInfo.length != 2 || uri.getHost() == null) {
      throw new IllegalStateException("lanci.verification.cloudinary-url is not valid");
    }
    return new CloudinaryCredentials(uri.getHost(), userInfo[0], userInfo[1]);
  }

  /** Cloudinary signs the sorted {@code name=value} pairs, joined by &, with the secret appended (SHA-1). */
  String sign(Map<String, String> params) {
    String toSign = new TreeMap<>(params).entrySet().stream()
        .map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("&"));
    try {
      byte[] digest = MessageDigest.getInstance("SHA-1").digest((toSign + apiSecret).getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  @Override
  public String toString() {
    return "CloudinaryCredentials[cloud=" + cloud + "]";
  }
}
