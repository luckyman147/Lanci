package tn.lanci.marketplace.infra.portfolio;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.marketplace.app.port.PortfolioPorts.ImageStorage;
import tn.lanci.marketplace.infra.config.MarketProperties;

/**
 * Image files in a folder (development and single-server use). The file name is the random image id and
 * nothing a user typed, so a request can never name another path. Cloudinary (public delivery, architecture
 * v1.3 section 7) is the production adapter to add behind the same port.
 */
@Component
@ConditionalOnProperty(name = "lanci.marketplace.storage", havingValue = "local", matchIfMissing = true)
public class LocalImageStorage implements ImageStorage {

  private final Path root;

  LocalImageStorage(MarketProperties props) {
    this.root = Path.of(props.portfolioPath()).toAbsolutePath().normalize();
  }

  @Override
  public void put(UUID id, byte[] bytes) {
    try {
      Files.createDirectories(root);
      Files.write(file(id), bytes);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public Optional<byte[]> get(UUID id) {
    try {
      Path file = file(id);
      return Files.exists(file) ? Optional.of(Files.readAllBytes(file)) : Optional.empty();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void delete(UUID id) {
    try {
      Files.deleteIfExists(file(id));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private Path file(UUID id) {
    return root.resolve(id + ".img");
  }
}
