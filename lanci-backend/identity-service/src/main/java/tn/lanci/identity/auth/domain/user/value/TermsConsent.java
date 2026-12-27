package tn.lanci.identity.auth.domain.user.value;

import java.time.Instant;

/** Proof that the user accepted a given version of the terms (not just a checkbox). */
public record TermsConsent(String version, Instant acceptedAt) {}
