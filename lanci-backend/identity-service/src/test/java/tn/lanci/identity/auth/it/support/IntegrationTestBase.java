package tn.lanci.identity.auth.it.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.icegreen.greenmail.util.GreenMail;
import com.icegreen.greenmail.util.ServerSetup;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import tn.lanci.identity.IdentityServiceApplication;
import tn.lanci.identity.auth.it.support.TestClockConfig.MutableClock;

/**
 * One real PostgreSQL and one in-JVM SMTP server for every integration test. The outbox relay is
 * off; tests call it explicitly. Each test uses its own unique emails, so tests do not collide.
 */
@SpringBootTest(classes = IdentityServiceApplication.class)
@AutoConfigureMockMvc
@Import({TestClockConfig.class, BareResponses.class})
public abstract class IntegrationTestBase {

  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
  protected static final GreenMail MAIL =
      new GreenMail(new ServerSetup(3025, "127.0.0.1", ServerSetup.PROTOCOL_SMTP));

  protected static final java.nio.file.Path STORAGE = newStorageFolder();

  static {
    POSTGRES.start();
    MAIL.start();
  }

  private static java.nio.file.Path newStorageFolder() {
    try {
      return java.nio.file.Files.createTempDirectory("lanci-documents");
    } catch (java.io.IOException e) {
      throw new IllegalStateException(e);
    }
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", POSTGRES::getUsername);
    registry.add("spring.datasource.password", POSTGRES::getPassword);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
    registry.add("spring.mail.host", () -> "127.0.0.1");
    registry.add("spring.mail.port", () -> "3025");
    registry.add("lanci.auth.secret-key", () -> "dGVzdC1vbmx5LTMyLWJ5dGUta2V5LWZvci1sYW5jaSE=");
    registry.add("lanci.auth.jwt.ephemeral-keys", () -> "true");
    registry.add("lanci.auth.cookie-secure", () -> "false");
    registry.add("lanci.outbox.relay-enabled", () -> "false");
    registry.add("lanci.verification.storage", () -> "local");
    registry.add("lanci.verification.local-storage-path", () -> STORAGE.toString());
    registry.add("lanci.verification.master-key", () -> "ZGV2LW9ubHktdmVyaWZpY2F0aW9uLW1hc3Rlci1rZXk=");
    registry.add("lanci.verification.cin-pepper", () -> "ZGV2LW9ubHktY2luLXBlcHBlci1mb3ItbGFuY2ktMDEyMzQ1Njc4OQ==");
    registry.add("lanci.verification.internal-token", () -> "test-internal-token");
    registry.add("lanci.verification.jobs-enabled", () -> "false");
    registry.add("lanci.mail.daily-cap", () -> "100000");
  }

  @Autowired protected MockMvc mvc;
  @Autowired protected ObjectMapper mapper;
  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected MutableClock clock;
  @Autowired protected Sessions sessions;
}
