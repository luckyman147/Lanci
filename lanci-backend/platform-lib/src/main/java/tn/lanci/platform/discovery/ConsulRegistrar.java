package tn.lanci.platform.discovery;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Service discovery: when the service has started it tells Consul "I am here" with a health check, and when
 * it stops it says goodbye. The gateway (nginx) then finds healthy instances by name, and a crashed instance
 * drops out by itself because its health check fails. Switched on only when {@code lanci.discovery.consul-url}
 * is set; if Consul is not there yet the service keeps trying in the background and never fails to start.
 */
@Component
@ConditionalOnProperty(prefix = "lanci.discovery", name = "consul-url")
public class ConsulRegistrar {

  private static final Logger LOG = LoggerFactory.getLogger(ConsulRegistrar.class);
  private static final ObjectMapper JSON = new ObjectMapper();

  private final String consul;
  private final String name;
  private final String address;
  private final int port;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
    Thread thread = new Thread(r, "consul-registrar");
    thread.setDaemon(true);
    return thread;
  });
  private volatile boolean registered;

  ConsulRegistrar(@Value("${lanci.discovery.consul-url}") String consul,
      @Value("${spring.application.name}") String name,
      @Value("${lanci.discovery.address:}") String address, @Value("${server.port:8080}") int port) {
    this.consul = consul.replaceAll("/+$", "");
    this.name = name;
    this.address = address.isBlank() ? ownAddress() : address;
    this.port = port;
  }

  @EventListener(ApplicationReadyEvent.class)
  void onReady() {
    scheduler.execute(this::attempt);
  }

  private void attempt() {
    if (!registerNow()) {
      scheduler.schedule(this::attempt, 5, TimeUnit.SECONDS);
    }
  }

  /** The id is stable for this address and port, so registering twice never makes two entries. */
  String id() {
    return name + "-" + address + "-" + port;
  }

  String registration() throws JsonProcessingException {
    return JSON.writeValueAsString(Map.of("ID", id(), "Name", name, "Address", address, "Port", port,
        "Tags", List.of("lanci"), "Check", Map.of("HTTP", "http://" + address + ":" + port + "/actuator/health",
            "Interval", "10s", "Timeout", "2s", "DeregisterCriticalServiceAfter", "1m")));
  }

  boolean registerNow() {
    try {
      registered = send("/v1/agent/service/register", registration());
    } catch (JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
    if (registered) {
      LOG.info("registered in Consul as {} at {}:{}", name, address, port);
    } else {
      LOG.warn("Consul is not reachable at {}; will retry", consul);
    }
    return registered;
  }

  @PreDestroy
  void deregister() {
    scheduler.shutdownNow();
    if (registered && send("/v1/agent/service/deregister/" + id(), "")) {
      LOG.info("removed from Consul: {}", id());
    }
  }

  private boolean send(String path, String body) {
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(consul + path)).timeout(Duration.ofSeconds(3))
          .header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(body)).build();
      return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
    } catch (IOException e) {
      return false;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  /** The address the other services reach this one at: this container's own address. */
  private static String ownAddress() {
    try {
      return InetAddress.getLocalHost().getHostAddress();
    } catch (IOException e) {
      return "127.0.0.1";
    }
  }
}
