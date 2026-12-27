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
import tn.lanci.marketplace.app.port.PortfolioPorts.CvStorage;

/**
 * CVs on Cloudinary as private files: raw resources with delivery type "authenticated", so no public address
 * exists. They are read back with a signed request made by this service, after it checked who is asking.
 */
@Component
@ConditionalOnProperty(name = "lanci.marketplace.storage", havingValue = "cloudinary")
public class CloudinaryCvStorage implements CvStorage {

  private static final Duration TIMEOUT = Duration.ofSeconds(20);

  private final CloudinaryCredentials account;
  private final String apiBase;
  private final String folder;
  private final Clock clock;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  CloudinaryCvStorage(@Value("${lanci.marketplace.cloudinary-url:}") String url,
      @Value("${lanci.marketplace.cloudinary-api-base:https://api.cloudinary.com}") String apiBase,
      @Value("${lanci.marketplace.environment:dev}") String environment, Clock clock) {
    this.account = CloudinaryCredentials.parse(url);
    this.apiBase = apiBase;
    this.folder = "lanci/" + environment + "/cv/";
    this.clock = clock;
  }

  @Override
  public void put(UUID id, byte[] bytes) {
    Map<String, String> params = signed(Map.of("public_id", folder + id + ".pdf", "type", "authenticated"));
    String boundary = "lanci" + UUID.randomUUID().toString().replace("-", "");
    ByteArrayOutputStream body = new ByteArrayOutputStream();
    try {
      for (var e : params.entrySet()) {
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + e.getKey()
            + "\"\r\n\r\n" + e.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
      }
      body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cv\""
          + "\r\nContent-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
      body.write(bytes);
      body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    HttpResponse<byte[]> response = send(HttpRequest.newBuilder(URI.create(apiUrl("raw/upload"))).timeout(TIMEOUT)
        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
        .POST(BodyPublishers.ofByteArray(body.toByteArray())).build());
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("CV storage refused the upload (status " + response.statusCode() + ")");
    }
  }

  @Override
  public Optional<byte[]> get(UUID id) {
    Map<String, String> params = signed(Map.of("public_id", folder + id + ".pdf", "type", "authenticated"));
    HttpResponse<byte[]> response = send(HttpRequest.newBuilder(URI.create(apiUrl("raw/download") + "?" + encode(params)))
        .timeout(TIMEOUT).GET().build());
    if (response.statusCode() == 404) {
      return Optional.empty();
    }
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("CV storage could not read the file (status " + response.statusCode() + ")");
    }
    return Optional.of(response.body());
  }

  @Override
  public void delete(UUID id) {
    Map<String, String> params = signed(
        Map.of("public_id", folder + id + ".pdf", "type", "authenticated", "invalidate", "true"));
    HttpResponse<byte[]> response = send(HttpRequest.newBuilder(URI.create(apiUrl("raw/destroy"))).timeout(TIMEOUT)
        .header("Content-Type", "application/x-www-form-urlencoded").POST(BodyPublishers.ofString(encode(params))).build());
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("CV storage could not delete the file (status " + response.statusCode() + ")");
    }
  }

  private Map<String, String> signed(Map<String, String> params) {
    Map<String, String> all = new LinkedHashMap<>(params);
    all.put("timestamp", String.valueOf(clock.instant().getEpochSecond()));
    String signature = account.sign(all);
    all.put("api_key", account.apiKey());
    all.put("signature", signature);
    return all;
  }

  private static String encode(Map<String, String> params) {
    return params.entrySet().stream()
        .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
        .reduce((a, b) -> a + "&" + b).orElse("");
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
      throw new IllegalStateException("Interrupted while reaching CV storage", e);
    }
  }
}
