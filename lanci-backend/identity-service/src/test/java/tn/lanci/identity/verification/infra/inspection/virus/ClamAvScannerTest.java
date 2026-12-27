package tn.lanci.identity.verification.infra.inspection.virus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** The scanner speaks ClamAV's INSTREAM protocol; a small fake daemon answers. */
class ClamAvScannerTest {

  /** Serves one scan and returns the bytes the scanner streamed. */
  private static Thread daemon(ServerSocket server, String reply, AtomicReference<byte[]> received) {
    Thread thread = new Thread(() -> {
      try (var socket = server.accept()) {
        var in = new DataInputStream(socket.getInputStream());
        byte[] command = in.readNBytes("zINSTREAM\0".length());
        assertThat(new String(command, StandardCharsets.US_ASCII)).isEqualTo("zINSTREAM\0");
        var body = new java.io.ByteArrayOutputStream();
        for (int length = in.readInt(); length > 0; length = in.readInt()) {
          body.write(in.readNBytes(length));
        }
        received.set(body.toByteArray());
        socket.getOutputStream().write((reply + "\0").getBytes(StandardCharsets.US_ASCII));
      } catch (IOException e) {
        throw new IllegalStateException(e);
      }
    });
    thread.start();
    return thread;
  }

  @Test
  void aCleanFileIsReportedCleanAndTheWholeFileIsStreamed() throws Exception {
    byte[] file = new byte[20_000];
    java.util.Arrays.fill(file, (byte) 7);
    var received = new AtomicReference<byte[]>();
    try (var server = new ServerSocket(0)) {
      Thread thread = daemon(server, "stream: OK", received);
      assertThat(new ClamAvScanner("127.0.0.1", server.getLocalPort()).isClean(file)).isTrue();
      thread.join(2000);
    }
    assertThat(received.get()).isEqualTo(file);
  }

  @Test
  void anInfectedFileIsReported() throws Exception {
    try (var server = new ServerSocket(0)) {
      Thread thread = daemon(server, "stream: Eicar-Signature FOUND", new AtomicReference<>());
      assertThat(new ClamAvScanner("127.0.0.1", server.getLocalPort()).isClean(new byte[] {1, 2, 3})).isFalse();
      thread.join(2000);
    }
  }

  @Test
  void whenTheScannerCannotBeReachedTheUploadFailsClosed() throws Exception {
    int closedPort;
    try (var server = new ServerSocket(0)) {
      closedPort = server.getLocalPort();
    }
    assertThatThrownBy(() -> new ClamAvScanner("127.0.0.1", closedPort).isClean(new byte[] {1}))
        .isInstanceOfSatisfying(VerificationException.class,
            e -> assertThat(e.error()).isEqualTo(VerificationError.STORAGE_UNAVAILABLE));
  }

  @Test
  void theLocalScannerSaysCleanAndTheServiceLogsAWarning() {
    assertThat(new NoVirusScanner().isClean(new byte[] {1})).isTrue();
  }
}
