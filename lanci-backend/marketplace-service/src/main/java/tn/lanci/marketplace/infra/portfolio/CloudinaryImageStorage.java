package tn.lanci.marketplace.infra.portfolio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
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
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.marketplace.app.port.PortfolioPorts.ImageStorage;

/**
 * Portfolio images on Cloudinary (signed upload, public delivery). The file name is the random image id,
 * under {@code lanci/<env>/portfolio/}. The app still answers {@code /portfolio/images/{id}}, so the
 * addresses clients already use do not change; it reads the file back from the Cloudinary delivery address.
 */
@Component
@ConditionalOnProperty(name = "lanci.marketplace.storage", havingValue = "cloudinary")
public class CloudinaryImageStorage implements ImageStorage {

  private static final Duration TIMEOUT = Duration.ofSeconds(20);

  private final CloudinaryCredentials account;
  private final String apiBase;
  private final String deliveryBase;
  private final String folder;
  private final Clock clock;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  CloudinaryImageStorage(@Value("${lanci.marketplace.cloudinary-url:}") String url,
      @Value("${lanci.marketplace.cloudinary-api-base:https://api.cloudinary.com}") String apiBase,
      @Value("${lanci.marketplace.cloudinary-delivery-base:https://res.cloudinary.com}") String deliveryBase,
      @Value("${lanci.marketplace.environment:dev}") String environment, Clock clock) {
    this.account = CloudinaryCredentials.parse(url);
    this.apiBase = apiBase;
    this.deliveryBase = deliveryBase;
    this.folder = "lanci/" + environment + "/portfolio/";
    this.clock = clock;
  }

  @Override
  public void put(UUID id, byte[] bytes) {
    Map<String, String> params = signed(Map.of("public_id", folder + id));
    String boundary = "lanci" + UUID.randomUUID().toString().replace("-", "");
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    try {
      for (var e : params.entrySet()) {
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + e.getKey()
            + "\"\r\n\r\n" + e.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
      }
      body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"image\""
          + "\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
      body.write(bytes);
      body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    HttpResponse<byte[]> response = send(HttpRequest.newBuilder(URI.create(apiUrl("image/upload"))).timeout(TIMEOUT)
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(BodyPublishers.ofByteArray(body.toByteArray())).build());
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("Image storage refused the upload (status " + response.statusCode() + ")");
    }
  }

  @Override
  public Optional<byte[]> get(UUID id) {
    HttpResponse<byte[]> response = send(HttpRequest.newBuilder(
        URI.create(deliveryBase + "/" + account.cloud() + "/image/upload/" + folder + id)).timeout(TIMEOUT).GET().build());
    if (response.statusCode() == 404) {
      return Optional.empty();
    }
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("Image storage could not read the file (status " + response.statusCode() + ")");
    }
    return Optional.of(response.body());
  }

  @Override
  public void delete(UUID id) {
    Map<String, String> params = signed(Map.of("public_id", folder + id, "invalidate", "true"));
    String form = params.entrySet().stream()
        .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
        .reduce((a, b) -> a + "&" + b).orElse("");
    HttpResponse<byte[]> response = send(HttpRequest.newBuilder(URI.create(apiUrl("image/destroy"))).timeout(TIMEOUT)
        .header("Content-Type", "application/x-www-form-urlencoded").POST(BodyPublishers.ofString(form)).build());
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("Image storage could not delete the file (status " + response.statusCode() + ")");
    }
  }

  /** Adds the timestamp, the account key and the signature; the secret itself never leaves the credentials. */
  private Map<String, String> signed(Map<String, String> params) {
    Map<String, String> all = new LinkedHashMap<>(params);
    all.put("timestamp", String.valueOf(clock.instant().getEpochSecond()));
    String signature = account.sign(all);
    all.put("api_key", account.apiKey());
    all.put("signature", signature);
    return all;
  }

  private String apiUrl(String path) {
    return apiBase + "/v1_1/" + account.cloud() + "/" + path;
  }

  private HttpResponse<byte[]> send(HttpRequest request) {
    try {
      return http.send(request, BodyHandlers.ofByteArray());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while reaching image storage", e);
    }
  }
}
