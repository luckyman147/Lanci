package tn.lanci.identity.verification.infra.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.infra.config.VerificationKeys;

class CryptoTest {

  private static final String MASTER = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
  private static final String PEPPER = Base64.getEncoder().encodeToString("pepper-pepper-pepper-pepper-pepper!".getBytes());
  private final VerificationKeys keys = VerificationKeys.of(MASTER, PEPPER, "v1");
  private final AesDocumentCrypto documents = new AesDocumentCrypto(keys);
  private final HmacCinVault vault = new HmacCinVault(keys);

  @Test
  void aDocumentComesBackIdenticalAndTheStoredBytesAreNotTheOriginal() {
    byte[] original = "the identity card".getBytes(StandardCharsets.UTF_8);
    var sealed = documents.encrypt(original);
    assertThat(sealed.bytes()).isNotEqualTo(original);
    assertThat(new String(sealed.bytes(), StandardCharsets.ISO_8859_1)).doesNotContain("identity card");
    assertThat(documents.decrypt(sealed.wrappedKey(), sealed.bytes())).isEqualTo(original);
  }

  @Test
  void everyFileHasItsOwnKeyAndItsOwnIv() {
    byte[] same = "same content".getBytes(StandardCharsets.UTF_8);
    var a = documents.encrypt(same);
    var b = documents.encrypt(same);
    assertThat(a.wrappedKey()).isNotEqualTo(b.wrappedKey());
    assertThat(a.bytes()).isNotEqualTo(b.bytes());
    // one file's key cannot open another file
    assertThatThrownBy(() -> documents.decrypt(a.wrappedKey(), b.bytes())).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aChangedByteIsDetectedAndNotDecrypted() {
    var sealed = documents.encrypt("content".getBytes(StandardCharsets.UTF_8));
    byte[] tampered = Arrays.copyOf(sealed.bytes(), sealed.bytes().length);
    tampered[tampered.length - 1] ^= 1;
    assertThatThrownBy(() -> documents.decrypt(sealed.wrappedKey(), tampered)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void aWrappedKeyFromAnotherMasterKeyIsRefused() {
    var sealed = documents.encrypt("x".getBytes(StandardCharsets.UTF_8));
    var other = new AesDocumentCrypto(VerificationKeys.of(
        Base64.getEncoder().encodeToString("ffffffffffffffffffffffffffffffff".getBytes()), PEPPER, "v1"));
    assertThatThrownBy(() -> other.decrypt(sealed.wrappedKey(), sealed.bytes())).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void theCinIsEncryptedButCanBeReadBack() {
    var sealed = vault.seal("01234567");
    assertThat(sealed.encrypted()).doesNotContain("01234567");
    assertThat(sealed.lastDigits()).isEqualTo("4567");
    assertThat(vault.open(sealed)).isEqualTo("01234567");
  }

  @Test
  void theSameCinAlwaysGivesTheSameHashAndOtherCinsDiffer() {
    assertThat(vault.hash("01234567")).isEqualTo(vault.hash("01234567")).hasSize(64);
    assertThat(vault.hash("01234567")).isNotEqualTo(vault.hash("01234568"));
    assertThat(vault.seal("01234567").hash()).isEqualTo(vault.hash("01234567"));
  }

  @Test
  void theHashDependsOnTheSecretPepper() {
    var other = new HmacCinVault(VerificationKeys.of(MASTER,
        Base64.getEncoder().encodeToString("another-pepper-another-pepper-xx".getBytes()), "v1"));
    assertThat(other.hash("01234567")).isNotEqualTo(vault.hash("01234567"));
  }

  @Test
  void weakOrMissingKeysStopTheService() {
    assertThatThrownBy(() -> VerificationKeys.of("", PEPPER, "v1")).hasMessageContaining("master-key");
    assertThatThrownBy(() -> VerificationKeys.of(Base64.getEncoder().encodeToString(new byte[16]), PEPPER, "v1"))
        .hasMessageContaining("32 bytes");
    assertThatThrownBy(() -> VerificationKeys.of(MASTER, Base64.getEncoder().encodeToString(new byte[8]), "v1"))
        .hasMessageContaining("pepper");
  }
}
