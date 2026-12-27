package tn.lanci.marketplace.infra.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.infra.config.MarketBeans;
import tn.lanci.marketplace.infra.config.MarketProperties;

/** The call to identity-service: what it sends, what it understands, and what happens when it fails. */
class IdentityStudentDirectoryTest {

  private HttpServer server;
  private int status = 200;
  private String body = "{}";
  private final List<String> seen = new ArrayList<>();

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      seen.add(exchange.getRequestURI().getPath() + "|" + exchange.getRequestHeaders().getFirst("X-Internal-Token"));
      byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(status, bytes.length);
      exchange.getResponseBody().write(bytes);
      exchange.close();
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private IdentityStudentDirectory directory() {
    var props = new MarketProperties("http://127.0.0.1:" + server.getAddress().getPort(), "shared-secret", null, null, null, null);
    RestClient client = new MarketBeans().identityClient(props);
    return new IdentityStudentDirectory(client, props);
  }

  @Test
  void itSendsTheSecretAndReadsTheVerifiedStudent() {
    UUID id = UUID.randomUUID();
    body = "{\"studentId\":\"" + id + "\",\"verified\":true,\"status\":\"APPROVED\",\"fullName\":\"Yosri Ben Salah\","
        + "\"school\":\"ISTICOM Sousse\",\"fieldOfStudy\":\"CS\",\"validUntil\":\"2027-09-30\"}";

    var standing = directory().standing(id);

    assertThat(standing.verified()).isTrue();
    assertThat(standing.fullName()).isEqualTo("Yosri Ben Salah");
    assertThat(standing.fieldOfStudy()).isEqualTo("CS");
    assertThat(seen).containsExactly("/api/v1/internal/students/" + id + "/status|shared-secret");
  }

  @Test
  void aStudentWhoIsNotVerifiedComesBackAsSuch() {
    body = "{\"verified\":false,\"status\":\"NOT_STARTED\"}";
    assertThat(directory().standing(UUID.randomUUID()).verified()).isFalse();
  }

  @Test
  void anyFailureMeansIdentityIsUnavailableAndNobodyIsTreatedAsVerified() {
    status = 401;
    assertThatThrownBy(() -> directory().standing(UUID.randomUUID())).isInstanceOfSatisfying(MarketException.class,
        e -> assertThat(e.error()).isEqualTo(MarketError.IDENTITY_UNAVAILABLE));
    server.stop(0);
    assertThatThrownBy(() -> directory().standing(UUID.randomUUID())).isInstanceOf(MarketException.class);
  }
}
