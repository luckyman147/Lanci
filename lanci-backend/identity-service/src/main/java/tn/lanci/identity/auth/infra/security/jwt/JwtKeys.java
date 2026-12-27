package tn.lanci.identity.auth.infra.security.jwt;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * The RSA key pair that signs access tokens. Production reads PEM files from the secret store;
 * only when {@code lanci.auth.jwt.ephemeral-keys=true} (dev and tests) a throw-away pair is made.
 */
@Component
public class JwtKeys {

  private static final Logger LOG = LoggerFactory.getLogger(JwtKeys.class);

  private final RSAKey signingKey;

  JwtKeys(@Value("${lanci.auth.jwt.private-key-path:}") String privatePath,
      @Value("${lanci.auth.jwt.public-key-path:}") String publicPath,
      @Value("${lanci.auth.jwt.ephemeral-keys:false}") boolean ephemeral) {
    this.signingKey = privatePath.isBlank() ? generate(ephemeral) : load(privatePath, publicPath);
  }

  public RSAKey signingKey() {
    return signingKey;
  }

  public RSAPublicKey publicKey() {
    try {
      return signingKey.toRSAPublicKey();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  /** The public half, as published at /.well-known/jwks.json. */
  public JWKSet publicJwks() {
    return new JWKSet(signingKey.toPublicJWK());
  }

  private static RSAKey generate(boolean ephemeral) {
    if (!ephemeral) {
      throw new IllegalStateException("Set lanci.auth.jwt.private-key-path and public-key-path");
    }
    LOG.warn("Using a throw-away JWT signing key: development and tests only");
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      KeyPair pair = generator.generateKeyPair();
      return build((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Cannot generate a signing key", e);
    }
  }

  private static RSAKey load(String privatePath, String publicPath) {
    try {
      KeyFactory factory = KeyFactory.getInstance("RSA");
      RSAPrivateKey priv = (RSAPrivateKey) factory.generatePrivate(
          new PKCS8EncodedKeySpec(pem(privatePath)));
      RSAPublicKey pub = (RSAPublicKey) factory.generatePublic(
          new X509EncodedKeySpec(pem(publicPath)));
      return build(pub, priv);
    } catch (GeneralSecurityException | IOException e) {
      throw new IllegalStateException("Cannot read the JWT signing keys", e);
    }
  }

  private static RSAKey build(RSAPublicKey pub, RSAPrivateKey priv) {
    try {
      RSAKey withoutId = new RSAKey.Builder(pub).privateKey(priv).keyUse(KeyUse.SIGNATURE)
          .algorithm(JWSAlgorithm.RS256).build();
      return new RSAKey.Builder(withoutId).keyID(withoutId.computeThumbprint().toString()).build();
    } catch (JOSEException e) {
      throw new IllegalStateException(e);
    }
  }

  private static byte[] pem(String path) throws IOException {
    String text = Files.readString(Path.of(path), StandardCharsets.US_ASCII)
        .replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
    return Base64.getDecoder().decode(text);
  }
}
