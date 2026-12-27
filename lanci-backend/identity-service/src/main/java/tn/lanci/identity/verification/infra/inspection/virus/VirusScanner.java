package tn.lanci.identity.verification.infra.inspection.virus;

/** Looks for malware in an uploaded file before anything else touches it. */
public interface VirusScanner {

  /** @return true when the file is clean; throws when the scanner cannot answer (fail closed) */
  boolean isClean(byte[] file);
}
