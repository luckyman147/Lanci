package tn.lanci.identity.verification.infra.inspection.virus;

import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** ClamAV over its INSTREAM protocol. Used when {@code lanci.verification.clamav-host} is set. */
@Component
@ConditionalOnExpression("'${lanci.verification.clamav-host:}' != ''")
public class ClamAvScanner implements VirusScanner {

  private static final int CHUNK = 8192;
  private static final int TIMEOUT_MS = 10_000;

  private final String host;
  private final int port;

  ClamAvScanner(@Value("${lanci.verification.clamav-host}") String host,
      @Value("${lanci.verification.clamav-port:3310}") int port) {
    this.host = host;
    this.port = port;
  }

  @Override
  public boolean isClean(byte[] file) {
    try (Socket socket = new Socket()) {
      socket.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
      socket.setSoTimeout(TIMEOUT_MS);
      DataOutputStream out = new DataOutputStream(socket.getOutputStream());
      out.write("zINSTREAM\0".getBytes(StandardCharsets.US_ASCII));
      for (int offset = 0; offset < file.length; offset += CHUNK) {
        int length = Math.min(CHUNK, file.length - offset);
        out.writeInt(length);
        out.write(file, offset, length);
      }
      out.writeInt(0);
      out.flush();
      String reply = new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII).trim();
      if (reply.endsWith("OK")) {
        return true;
      }
      if (reply.endsWith("FOUND")) {
        return false;
      }
      throw new IOException("Unexpected scanner reply");
    } catch (IOException e) {
      throw new VerificationException(VerificationError.STORAGE_UNAVAILABLE,
          "The file scanner is not available, try again in a moment");
    }
  }
}
