package tn.lanci.marketplace.infra.portfolio;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tn.lanci.marketplace.app.port.PortfolioPorts.CvStorage;
import tn.lanci.marketplace.infra.config.MarketProperties;

/** CV files in a folder next to the portfolio images (development and single-server use). The name is a random id. */
@Component
@ConditionalOnProperty(name = "lanci.marketplace.storage", havingValue = "local", matchIfMissing = true)
public class LocalCvStorage implements CvStorage {

  private final Path root;

  LocalCvStorage(MarketProperties props) {
    this.root = Path.of(props.portfolioPath(), "cv").toAbsolutePath().normalize();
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
    return root.resolve(id + ".pdf");
  }
}
