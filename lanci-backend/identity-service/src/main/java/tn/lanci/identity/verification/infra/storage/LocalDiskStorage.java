package tn.lanci.identity.verification.infra.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.identity.verification.app.port.VerificationPorts.DocumentStorage;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;

/** Local work and tests: encrypted files in a folder. Production uses Cloudinary. */
@Component
@ConditionalOnProperty(name = "lanci.verification.storage", havingValue = "local")
public class LocalDiskStorage implements DocumentStorage {

  private static final Pattern SAFE_KEY = Pattern.compile("[0-9a-f-]{36}/[0-9a-f-]{36}");

  private final Path root;

  LocalDiskStorage(@Value("${lanci.verification.local-storage-path:./data/identity-documents}") String root) {
    this.root = Path.of(root).toAbsolutePath().normalize();
  }

  @Override
  public void put(String key, byte[] encrypted) {
    Path file = resolve(key);
    try {
      Files.createDirectories(file.getParent());
      Files.write(file, encrypted);
    } catch (IOException e) {
      throw new VerificationException(VerificationError.STORAGE_UNAVAILABLE, "Could not store the file");
    }
  }

  @Override
  public byte[] get(String key) {
    try {
      return Files.readAllBytes(resolve(key));
    } catch (NoSuchFileException e) {
      throw new VerificationException(VerificationError.NOT_FOUND, "The document is no longer stored");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void delete(String key) {
    try {
      Files.deleteIfExists(resolve(key));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Path resolve(String key) {
    if (!SAFE_KEY.matcher(key).matches()) {
      throw new IllegalArgumentException("Unexpected storage key");
    }
    return root.resolve(key + ".bin");
  }
}
