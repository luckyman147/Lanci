package tn.lanci.identity.verification.domain.casefile.parts;

import java.time.Instant;

/** The privacy notice the student accepted, kept as a record (V-10). */
public record Consent(String version, Instant at) {}
