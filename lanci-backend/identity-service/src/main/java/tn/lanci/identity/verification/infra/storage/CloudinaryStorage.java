package tn.lanci.identity.verification.infra.storage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/**
 * Cloudinary as the resting place of the encrypted files: raw resources with delivery type
 * "authenticated", so no public URL exists. The service encrypts before upload, so Cloudinary only
 * ever holds ciphertext under {@code lanci/<env>/identity/<case id>/}.
 */
@Component
@ConditionalOnProperty(name = "lanci.verification.storage", havingValue = "cloudinary", matchIfMissing = true)
public class CloudinaryStorage implements DocumentStorage {

  private static final Duration TIMEOUT = Duration.ofSeconds(20);

  private final CloudinaryCredentials account;
  private final String apiBase;
  private final String folder;
  private final Clock clock;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  CloudinaryStorage(@Value("${lanci.verification.cloudinary-url:}") String url,
      @Value("${lanci.verification.cloudinary-api-base:https://api.cloudinary.com}") String apiBase,
      @Value("${lanci.verification.environment:dev}") String environment, Clock clock) {
    this.account = CloudinaryCredentials.parse(url);
    this.apiBase = apiBase;
    this.folder = "lanci/" + environment + "/identity/";
    this.clock = clock;
  }

  @Override
  public void put(String key, byte[] encrypted) {
    Map<String, String> params = signed(Map.of("public_id", folder + key + ".bin", "type", "authenticated"));
    String boundary = "lanci" + UUID.randomUUID().toString().replace("-", "");
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    try {
      for (var e : params.entrySet()) {
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + e.getKey()
            + "\"\r\n\r\n" + e.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
      }
      body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"blob\""
          + "\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
      body.write(encrypted);
      body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
    send(HttpRequest.newBuilder(url("raw/upload")).timeout(TIMEOUT)
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(BodyPublishers.ofByteArray(body.toByteArray())).build(), "store");
  }

  @Override
  public byte[] get(String key) {
    Map<String, String> params = signed(Map.of("public_id", folder + key + ".bin", "type", "authenticated"));
    String query = params.entrySet().stream()
        .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
        .reduce((a, b) -> a + "&" + b).orElse("");
    return send(HttpRequest.newBuilder(url("raw/download?" + query)).timeout(TIMEOUT).GET().build(), "read");
  }

  @Override
  public void delete(String key) {
    Map<String, String> params = signed(
        Map.of("public_id", folder + key + ".bin", "type", "authenticated", "invalidate", "true"));
    String form = params.entrySet().stream()
        .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
        .reduce((a, b) -> a + "&" + b).orElse("");
    send(HttpRequest.newBuilder(url("raw/destroy")).timeout(TIMEOUT)
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(BodyPublishers.ofString(form)).build(), "delete");
  }

  /** Adds the timestamp, the account key and the signature; the secret itself never leaves this class. */
  private Map<String, String> signed(Map<String, String> params) {
    Map<String, String> all = new LinkedHashMap<>(params);
    all.put("timestamp", String.valueOf(clock.instant().getEpochSecond()));
    String signature = account.sign(all);
    all.put("api_key", account.apiKey());
    all.put("signature", signature);
    return all;
  }

  private URI url(String path) {
    return URI.create(apiBase + "/v1_1/" + account.cloud() + "/" + path);
  }

  private byte[] send(HttpRequest request, String action) {
    try {
      HttpResponse<byte[]> response = http.send(request, BodyHandlers.ofByteArray());
      if (response.statusCode() / 100 != 2) {
        throw new VerificationException(VerificationError.STORAGE_UNAVAILABLE,
            "Could not " + action + " the file (storage answered " + response.statusCode() + ")");
      }
      return response.body();
    } catch (IOException e) {
      throw new VerificationException(VerificationError.STORAGE_UNAVAILABLE, "Could not " + action + " the file");
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new VerificationException(VerificationError.STORAGE_UNAVAILABLE, "Could not " + action + " the file");
    }
  }
}
