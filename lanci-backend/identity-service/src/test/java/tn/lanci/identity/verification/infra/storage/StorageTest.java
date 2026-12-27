package tn.lanci.identity.verification.infra.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

class StorageTest {

  private static final String KEY = UUID.randomUUID() + "/" + UUID.randomUUID();

  record Call(String method, String path, String query, String body) {}

  private HttpServer server;
  private final List<Call> calls = new ArrayList<>();
  private int status = 200;
  private byte[] answer = new byte[0];

  @BeforeEach
  void startFakeCloudinary() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
      calls.add(new Call(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
          String.valueOf(exchange.getRequestURI().getRawQuery()), body));
      exchange.sendResponseHeaders(status, answer.length == 0 ? -1 : answer.length);
      if (answer.length > 0) {
        exchange.getResponseBody().write(answer);
      }
      exchange.close();
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private CloudinaryStorage cloudinary() {
    return new CloudinaryStorage("cloudinary://123456:s3cr3t@demo-cloud",
        "http://127.0.0.1:" + server.getAddress().getPort(), "dev",
        Clock.fixed(Instant.parse("2026-12-14T09:30:00Z"), ZoneOffset.UTC));
  }

  @Test
  void uploadSendsOnlyCiphertextAsAPrivateAuthenticatedRawFileWithAValidSignature() throws Exception {
    cloudinary().put(KEY, "CIPHERTEXT".getBytes(StandardCharsets.UTF_8));

    Call call = calls.get(0);
    assertThat(call.method()).isEqualTo("POST");
    assertThat(call.path()).isEqualTo("/v1_1/demo-cloud/raw/upload");
    assertThat(call.body()).contains("CIPHERTEXT")
        .contains("name=\"type\"\r\n\r\nauthenticated")
        .contains("name=\"public_id\"\r\n\r\nlanci/dev/identity/" + KEY + ".bin")
        .contains("name=\"api_key\"\r\n\r\n123456");
    long timestamp = Instant.parse("2026-12-14T09:30:00Z").getEpochSecond();
    String expected = sha1("public_id=lanci/dev/identity/" + KEY + ".bin&timestamp=" + timestamp
        + "&type=authenticated" + "s3cr3t");
    assertThat(call.body()).contains("name=\"signature\"\r\n\r\n" + expected);
    assertThat(call.body()).doesNotContain("s3cr3t");
  }

  @Test
  void downloadUsesASignedPrivateUrlAndReturnsTheBytes() {
    answer = "CIPHERTEXT".getBytes(StandardCharsets.UTF_8);
    assertThat(cloudinary().get(KEY)).isEqualTo(answer);
    Call call = calls.get(0);
    assertThat(call.method()).isEqualTo("GET");
    assertThat(call.path()).isEqualTo("/v1_1/demo-cloud/raw/download");
    assertThat(call.query()).contains("type=authenticated").contains("api_key=123456").contains("signature=")
        .doesNotContain("s3cr3t");
  }

  @Test
  void deleteInvalidatesTheCachedCopyToo() {
    cloudinary().delete(KEY);
    Call call = calls.get(0);
    assertThat(call.path()).isEqualTo("/v1_1/demo-cloud/raw/destroy");
    assertThat(call.body()).contains("invalidate=true").contains("type=authenticated");
  }

  @Test
  void aStorageFailureIsReportedAsUnavailableWithoutLeakingDetails() {
    status = 500;
    assertThatThrownBy(() -> cloudinary().put(KEY, new byte[] {1}))
        .isInstanceOfSatisfying(VerificationException.class,
            e -> assertThat(e.error()).isEqualTo(VerificationError.STORAGE_UNAVAILABLE));
  }

  @Test
  void theSecretNeverShowsInTheCredentialsText() {
    var credentials = CloudinaryCredentials.parse("cloudinary://123456:s3cr3t@demo-cloud");
    assertThat(credentials.toString()).doesNotContain("s3cr3t").contains("demo-cloud");
    assertThatThrownBy(() -> CloudinaryCredentials.parse("")).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> CloudinaryCredentials.parse("cloudinary://onlykey@cloud"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void localStorageRoundTripsAndRefusesKeysThatEscapeTheFolder(@TempDir Path folder) throws Exception {
    var storage = new LocalDiskStorage(folder.toString());
    storage.put(KEY, new byte[] {1, 2, 3});
    assertThat(storage.get(KEY)).containsExactly(1, 2, 3);
    storage.delete(KEY);
    assertThat(Files.exists(folder.resolve(KEY + ".bin"))).isFalse();
    assertThatThrownBy(() -> storage.get(KEY)).isInstanceOfSatisfying(VerificationException.class,
        e -> assertThat(e.error()).isEqualTo(VerificationError.NOT_FOUND));
    assertThatThrownBy(() -> storage.put("../../etc/passwd", new byte[0])).isInstanceOf(IllegalArgumentException.class);
  }

  private static String sha1(String text) throws Exception {
    return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.UTF_8)));
  }
}
