package tn.lanci.marketplace.api.opportunity;

import java.time.LocalDate;
import tn.lanci.marketplace.domain.opportunity.Opportunity.Content;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.domain.opportunity.WorkMode;

/** What a business sends to post or edit an opportunity. Problems are reported field by field. */
record OpportunityRequest(String title, String description, OpportunityType type, WorkMode mode, String city,
    Integer budgetMin, Integer budgetMax, LocalDate deadline) {

  Content toContent() {
    return new Content(title, description, type, mode, city, budgetMin, budgetMax, deadline);
  }
}
