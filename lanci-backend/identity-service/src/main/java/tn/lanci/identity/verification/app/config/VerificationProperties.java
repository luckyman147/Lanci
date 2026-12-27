package tn.lanci.identity.verification.app.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of the verification module (prefix lanci.verification). */
@ConfigurationProperties(prefix = "lanci.verification")
public record VerificationProperties(
    /** Version of the privacy notice the student accepts before uploading (V-10). */
    String privacyVersion,
    /** Documents are deleted this many days after the decision (V-09). */
    int retentionDays,
    /** Shared secret of the internal status endpoint until services have their own tokens. */
    String internalToken) {

  public VerificationProperties {
    if (privacyVersion == null || privacyVersion.isBlank()) privacyVersion = "1.0";
    if (retentionDays <= 0) retentionDays = 30;
    if (internalToken == null) internalToken = "";
  }
}
