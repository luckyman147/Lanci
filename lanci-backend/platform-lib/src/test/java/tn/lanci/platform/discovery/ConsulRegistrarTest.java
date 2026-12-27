package tn.lanci.platform.discovery;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Against a tiny fake Consul: what is sent when, and what happens when Consul is late or gone. */
class ConsulRegistrarTest {

  record Call(String method, String path, String body) {}

  private HttpServer consul;
  private final List<Call> calls = new CopyOnWriteArrayList<>();
  private final AtomicInteger failuresLeft = new AtomicInteger();

  @BeforeEach
  void startConsul() throws Exception {
    consul = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    consul.createContext("/", exchange -> {
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      calls.add(new Call(exchange.getRequestMethod(), exchange.getRequestURI().getPath(), body));
      int status = failuresLeft.getAndUpdate(n -> Math.max(0, n - 1)) > 0 ? 500 : 200;
      exchange.sendResponseHeaders(status, -1);
      exchange.close();
    });
    consul.start();
  }

  @AfterEach
  void stopConsul() {
    consul.stop(0);
  }

  private String url() {
    return "http://127.0.0.1:" + consul.getAddress().getPort() + "/";
  }

  @Test
  void registersWithAHealthCheckAndSaysGoodbye() throws Exception {
    ConsulRegistrar registrar = new ConsulRegistrar(url(), "marketplace-service", "10.1.2.3", 8083);

    assertThat(registrar.registerNow()).isTrue();
    Call register = calls.get(0);
    assertThat(register.method()).isEqualTo("PUT");
    assertThat(register.path()).isEqualTo("/v1/agent/service/register");
    JsonNode body = new ObjectMapper().readTree(register.body());
    assertThat(body.get("Name").asText()).isEqualTo("marketplace-service");
    assertThat(body.get("ID").asText()).isEqualTo("marketplace-service-10.1.2.3-8083");
    assertThat(body.get("Address").asText()).isEqualTo("10.1.2.3");
    assertThat(body.get("Port").asInt()).isEqualTo(8083);
    assertThat(body.at("/Check/HTTP").asText()).isEqualTo("http://10.1.2.3:8083/actuator/health");
    assertThat(body.at("/Check/DeregisterCriticalServiceAfter").asText()).isEqualTo("1m");

    registrar.deregister();
    assertThat(calls.get(1).path()).isEqualTo("/v1/agent/service/deregister/marketplace-service-10.1.2.3-8083");
  }

  @Test
  void keepsTryingInTheBackgroundUntilConsulAnswers() throws Exception {
    failuresLeft.set(1);
    ConsulRegistrar registrar = new ConsulRegistrar(url(), "identity-service", "", 8081);
    assertThat(registrar.id()).startsWith("identity-service-").endsWith("-8081");

    assertThat(registrar.registerNow()).isFalse();
    registrar.deregister(); // never registered: nothing to remove
    assertThat(calls).hasSize(1);

    failuresLeft.set(0);
    assertThat(registrar.registerNow()).isTrue();
    assertThat(calls).hasSize(2);
  }

  @Test
  void readyEventStartsRegistrationWithoutBlockingStartup() throws Exception {
    failuresLeft.set(0);
    ConsulRegistrar registrar = new ConsulRegistrar(url(), "ai", "10.0.0.9", 8084);
    registrar.onReady();
    for (int i = 0; i < 50 && calls.isEmpty(); i++) {
      Thread.sleep(50);
    }
    assertThat(calls).extracting(Call::path).containsExactly("/v1/agent/service/register");
    registrar.deregister();
    assertThat(new ArrayList<>(calls)).extracting(Call::path).last().asString().contains("deregister");
  }

  @Test
  void anUnreachableConsulIsNotAnError() {
    consul.stop(0);
    ConsulRegistrar registrar = new ConsulRegistrar("http://127.0.0.1:" + consul.getAddress().getPort(), "x",
        "10.0.0.1", 1);
    assertThat(registrar.registerNow()).isFalse();
    registrar.deregister();
  }
}
