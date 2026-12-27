package tn.lanci.marketplace.domain.company;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.error.MarketException.FieldIssue;

/** A business's public page (B-01). One company per owner. */
public record Company(UUID id, UUID ownerId, String name, String sector, String city, String description,
    String website) {

  public static Company create(UUID ownerId, String name, String sector, String city, String description,
      String website) {
    return of(UUID.randomUUID(), ownerId, name, sector, city, description, website);
  }

  /** The same company with new content; the id and the owner never change. */
  public Company edit(String newName, String newSector, String newCity, String newDescription, String newWebsite) {
    return of(id, ownerId, newName, newSector, newCity, newDescription, newWebsite);
  }

  private static Company of(UUID id, UUID owner, String name, String sector, String city, String description,
      String website) {
    List<FieldIssue> issues = new ArrayList<>();
    required(issues, "name", name, 120);
    required(issues, "sector", sector, 80);
    required(issues, "city", city, 80);
    required(issues, "description", description, 2000);
    String site = website == null || website.isBlank() ? null : website.trim();
    if (site != null && (site.length() > 200 || !site.matches("https?://\\S+"))) {
      issues.add(new FieldIssue("website", "WEBSITE_FORMAT"));
    }
    if (!issues.isEmpty()) {
      throw new MarketException(MarketError.VALIDATION_FAILED, "Check the highlighted fields", issues);
    }
    return new Company(id, owner, name.trim(), sector.trim(), city.trim(), description.trim(), site);
  }

  static void required(List<FieldIssue> issues, String field, String value, int max) {
    if (value == null || value.isBlank()) {
      issues.add(new FieldIssue(field, "REQUIRED"));
    } else if (value.trim().length() > max) {
      issues.add(new FieldIssue(field, "TOO_LONG"));
    }
  }
}
