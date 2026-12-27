package tn.lanci.marketplace.infra.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tn.lanci.marketplace.infra.config.MarketProperties;

class LocalImageStorageTest {

  @TempDir Path dir;

  private LocalImageStorage storage(Path root) {
    return new LocalImageStorage(new MarketProperties(null, null, null, null, null, root.toString()));
  }

  @Test
  void storesReadsAndDeletesByRandomIdOnly() throws Exception {
    LocalImageStorage storage = storage(dir.resolve("nested"));
    UUID id = UUID.randomUUID();
    assertThat(storage.get(id)).isEmpty();
    storage.put(id, new byte[] {1, 2, 3});
    assertThat(storage.get(id)).contains(new byte[] {1, 2, 3});
    assertThat(Files.list(dir.resolve("nested")).map(p -> p.getFileName().toString())).containsExactly(id + ".img");
    storage.delete(id);
    storage.delete(id); // deleting twice is fine
    assertThat(storage.get(id)).isEmpty();
  }

  @Test
  void anUnusableFolderIsAnError() throws Exception {
    Path file = Files.writeString(dir.resolve("a-file"), "x");
    LocalImageStorage storage = storage(file); // a folder cannot be created where a file is
    UUID id = UUID.randomUUID();
    assertThatThrownBy(() -> storage.put(id, new byte[1])).isInstanceOf(UncheckedIOException.class);
    assertThat(storage.get(id)).isEmpty();
  }

  @Test
  void defaultsToAFolderNextToTheService() {
    assertThat(new MarketProperties(null, null, null, null, null, null).portfolioPath())
        .isEqualTo("./data/portfolio-images");
  }
}
