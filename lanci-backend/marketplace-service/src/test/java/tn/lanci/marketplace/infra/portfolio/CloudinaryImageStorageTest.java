package tn.lanci.marketplace.infra.portfolio;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Against a fake Cloudinary: what is sent is signed, nothing secret travels, a missing file is an empty answer. */
class CloudinaryImageStorageTest {

  private HttpServer server;
  private final List<String> requests = new ArrayList<>();
  private final List<String> bodies = new ArrayList<>();
  private int status = 200;

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
      bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
      byte[] answer = "picture".getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(status, answer.length);
      exchange.getResponseBody().write(answer);
      exchange.close();
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private CloudinaryImageStorage storage() {
    String base = "http://127.0.0.1:" + server.getAddress().getPort();
    return new CloudinaryImageStorage("cloudinary://123:s3cret@democloud", base, base, "test",
        Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
  }

  @Test
  void uploadsSignedAndNeverSendsTheSecret() {
    UUID id = UUID.randomUUID();
    storage().put(id, "bytes".getBytes(StandardCharsets.UTF_8));

    assertThat(requests).containsExactly("POST /v1_1/democloud/image/upload");
    String body = bodies.get(0);
    assertThat(body).contains("lanci/test/portfolio/" + id).contains("name=\"api_key\"").contains("name=\"signature\"");
    assertThat(body).doesNotContain("s3cret");
  }

  @Test
  void readsFromTheDeliveryAddressAndSaysEmptyWhenMissing() {
    UUID id = UUID.randomUUID();
    assertThat(storage().get(id)).hasValueSatisfying(b -> assertThat(new String(b, StandardCharsets.UTF_8)).isEqualTo("picture"));
    assertThat(requests).containsExactly("GET /democloud/image/upload/lanci/test/portfolio/" + id);

    status = 404;
    assertThat(storage().get(id)).isEmpty();
  }

  @Test
  void deleteCallsDestroy() {
    storage().delete(UUID.randomUUID());
    assertThat(requests).containsExactly("POST /v1_1/democloud/image/destroy");
  }
}
