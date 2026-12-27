package tn.lanci.identity.verification.domain.cin;

/**
 * The CIN number never stored in clear: encrypted to be shown to a reviewer, and keyed-hashed to
 * find the same number on another account (V-09). {@code lastDigits} is what staff without
 * document access may see.
 */
public record SealedCin(String encrypted, String hash, String lastDigits) {}
