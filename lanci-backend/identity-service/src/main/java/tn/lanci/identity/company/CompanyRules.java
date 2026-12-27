package tn.lanci.identity.company;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tn.lanci.identity.verification.domain.error.VerificationError;
import tn.lanci.identity.verification.domain.error.VerificationException;
import tn.lanci.identity.verification.domain.error.VerificationException.FieldIssue;

/** What a company must give to be verified, and how it is checked before a reviewer sees it. */
final class CompanyRules {

  /**
   * Tunisian tax number (matricule fiscal): seven digits and a control letter, then optionally the VAT letter, the
   * category letter and the three digits of the establishment. Slashes and spaces are ignored. The exact format is
   * confirmed with a legal advisor before launch.
   */
  private static final String TAX_ID = "^\\d{7}[A-HJ-NP-TV-Z]([ABDNP][MNPCE]\\d{3})?$";

  /** The unique identifier of the national business registry: letters and digits, kept lenient on purpose. */
  private static final String REGISTRY = "^[A-Z0-9]{6,15}$";

  private CompanyRules() {}

  /** What the business typed, cleaned. */
  record Details(String legalName, String taxId, String registryNumber, String representativeName) {}

  static Details check(String legalName, String taxId, String registryNumber, String representativeName) {
    List<FieldIssue> issues = new ArrayList<>();
    String name = text(legalName);
    if (name.length() < 2 || name.length() > 120) {
      issues.add(new FieldIssue("legalName", name.isEmpty() ? "REQUIRED" : "LENGTH"));
    }
    String tax = compact(taxId);
    if (tax.isEmpty()) {
      issues.add(new FieldIssue("taxId", "REQUIRED"));
    } else if (!tax.matches(TAX_ID)) {
      issues.add(new FieldIssue("taxId", "TAX_ID_FORMAT"));
    }
    String registry = compact(registryNumber);
    if (registry.isEmpty()) {
      issues.add(new FieldIssue("registryNumber", "REQUIRED"));
    } else if (!registry.matches(REGISTRY)) {
      issues.add(new FieldIssue("registryNumber", "REGISTRY_FORMAT"));
    }
    String rep = text(representativeName);
    if (rep.length() < 2 || rep.length() > 120) {
      issues.add(new FieldIssue("representativeName", rep.isEmpty() ? "REQUIRED" : "LENGTH"));
    }
    if (!issues.isEmpty()) {
      throw new VerificationException(VerificationError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    return new Details(name, tax, registry, rep);
  }

  private static String text(String raw) {
    return raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
  }

  /** Upper case, without spaces, slashes, dashes and dots. */
  private static String compact(String raw) {
    return raw == null ? "" : raw.toUpperCase(Locale.ROOT).replaceAll("[\\s/.\\-]", "");
  }
}
