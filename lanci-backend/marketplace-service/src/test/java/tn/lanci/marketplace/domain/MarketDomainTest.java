package tn.lanci.marketplace.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tn.lanci.marketplace.domain.application.Application;
import tn.lanci.marketplace.domain.application.Application.Applicant;
import tn.lanci.marketplace.domain.application.ApplicationStatus;
import tn.lanci.marketplace.domain.company.Company;
import tn.lanci.marketplace.domain.error.MarketError;
import tn.lanci.marketplace.domain.error.MarketException;
import tn.lanci.marketplace.domain.opportunity.Opportunity;
import tn.lanci.marketplace.domain.opportunity.Opportunity.Content;
import tn.lanci.marketplace.domain.opportunity.OpportunityType;
import tn.lanci.marketplace.domain.opportunity.WorkMode;
import tn.lanci.marketplace.domain.opportunity.status.OpportunityStatus;

class MarketDomainTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

  private static Content content(LocalDate deadline) {
    return new Content(" Logo ", "A logo for a café", OpportunityType.LOGO, WorkMode.REMOTE, "Tunis", 300, 500, deadline);
  }

  private static Opportunity opportunity() {
    return Opportunity.post(UUID.randomUUID(), content(TODAY.plusDays(5)), TODAY);
  }

  private static void assertError(Runnable action, MarketError error) {
    assertThatThrownBy(action::run).isInstanceOfSatisfying(MarketException.class,
        e -> assertThat(e.error()).isEqualTo(error));
  }

  @Test
  void aNewOpportunityIsActiveAndTrimmed() {
    var o = opportunity();
    assertThat(o.status()).isEqualTo(OpportunityStatus.ACTIVE);
    assertThat(o.content().title()).isEqualTo("Logo");
  }

  @Test
  void theDeadlineMayBeTodayButNotYesterday() {
    assertThat(Opportunity.post(UUID.randomUUID(), content(TODAY), TODAY).acceptsApplications(TODAY)).isTrue();
    assertError(() -> Opportunity.post(UUID.randomUUID(), content(TODAY.minusDays(1)), TODAY), MarketError.VALIDATION_FAILED);
  }

  @Test
  void applicationsStopAfterTheDeadlineAndWhenNotActive() {
    var o = opportunity();
    assertThat(o.acceptsApplications(TODAY.plusDays(5))).isTrue();
    assertThat(o.acceptsApplications(TODAY.plusDays(6))).isFalse();
    o.pause();
    assertThat(o.acceptsApplications(TODAY)).isFalse();
  }

  @Test
  void aBudgetCannotBeNegativeOrBackwards() {
    var negative = new Content("T", "D", OpportunityType.WEB, WorkMode.ONSITE, "C", -1, null, TODAY);
    var backwards = new Content("T", "D", OpportunityType.WEB, WorkMode.ONSITE, "C", 500, 100, TODAY);
    assertError(() -> Opportunity.post(UUID.randomUUID(), negative, TODAY), MarketError.VALIDATION_FAILED);
    assertError(() -> Opportunity.post(UUID.randomUUID(), backwards, TODAY), MarketError.VALIDATION_FAILED);
    assertThat(Opportunity.post(UUID.randomUUID(),
        new Content("T", "D", OpportunityType.WEB, WorkMode.ONSITE, "C", null, null, TODAY), TODAY)).isNotNull();
  }

  @Test
  void closedAndDeletedOpportunitiesAreFinal() {
    var closed = opportunity();
    closed.close();
    assertError(closed::pause, MarketError.WRONG_STATE);
    assertError(closed::resume, MarketError.WRONG_STATE);
    assertError(() -> closed.edit(content(TODAY), TODAY), MarketError.WRONG_STATE);
    var deleted = opportunity();
    deleted.delete();
    assertError(deleted::close, MarketError.WRONG_STATE);
    assertError(deleted::delete, MarketError.WRONG_STATE);
  }

  @Test
  void aCompanyKeepsItsIdAndOwnerWhenEdited() {
    var owner = UUID.randomUUID();
    var c = Company.create(owner, "Café", "Food", "Tunis", "Nice place", " ");
    var edited = c.edit("Café 2", "Food", "Sfax", "Nicer place", "https://cafe.tn");
    assertThat(edited.id()).isEqualTo(c.id());
    assertThat(edited.ownerId()).isEqualTo(owner);
    assertThat(c.website()).isNull();
  }

  @Test
  void anApplicationNeedsAMessageOfTheRightLength() {
    var student = new Applicant(UUID.randomUUID(), "Yosri", "ISTICOM", "CS");
    assertError(() -> Application.send(UUID.randomUUID(), student, "short"), MarketError.VALIDATION_FAILED);
    assertError(() -> Application.send(UUID.randomUUID(), student, null), MarketError.VALIDATION_FAILED);
    assertThat(Application.send(UUID.randomUUID(), student, "  A real message here.  ").message())
        .isEqualTo("A real message here.");
  }

  @ParameterizedTest
  @EnumSource(ApplicationStatus.class)
  void onlyTheAllowedAnswersAreAccepted(ApplicationStatus from) {
    for (ApplicationStatus to : ApplicationStatus.values()) {
      var a = new Application(UUID.randomUUID(), UUID.randomUUID(), new Applicant(UUID.randomUUID(), "N", "S", "F"),
          "message message", from);
      if (from.next().contains(to)) {
        a.answer(to);
        assertThat(a.status()).isEqualTo(to);
      } else {
        assertError(() -> a.answer(to), MarketError.WRONG_STATE);
      }
    }
  }
}
