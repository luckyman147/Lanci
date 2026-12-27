package tn.lanci.identity.verification.domain.details;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import tn.lanci.identity.verification.domain.details.CardCheck.Reading;
import tn.lanci.identity.verification.domain.document.DocumentKind;

class CardCheckTest {

  private static Reading id(String... lines) {
    return CardCheck.read(DocumentKind.CIN_FRONT, List.of(lines), "Yosri Ben Salah", "ISTICOM Sousse",
        c -> c.equals("01234567"));
  }

  private static Reading student(String... lines) {
    return CardCheck.read(DocumentKind.STUDENT_CARD, List.of(lines), "Yosri Ben Salah", "ISTICOM Sousse", c -> false);
  }

  @Test
  void anIdCardIsRecognisedFromItsPrintedWordsWhateverTheAccentsAndCase() {
    assertThat(id("RÉPUBLIQUE TUNISIENNE", "carte d'identité nationale").looksLikeCard()).isTrue();
    assertThat(id("الجمهورية التونسية", "بطاقة التعريف الوطنية").looksLikeCard()).isTrue();
  }

  @Test
  void oneCueAloneIsEnoughOnlyWhenTheNameIsAlsoThere() {
    assertThat(id("Carte", "Menu").looksLikeCard()).isFalse();
    assertThat(id("Carte", "BEN SALAH Yosri").looksLikeCard()).isTrue();
  }

  @Test
  void textThatIsNotACardIsNotACard() {
    assertThat(id("Menu du jour", "Salade", "12 dinars").looksLikeCard()).isFalse();
    assertThat(student("Facture", "Total 45 TND").looksLikeCard()).isFalse();
  }

  @Test
  void theNameMustBeThereInEveryWordInAnyOrder() {
    assertThat(id("republique tunisienne", "SALAH BEN Yosri").nameFound()).isTrue();
    assertThat(id("republique tunisienne", "Yosri Ben").nameFound()).isFalse();
  }

  @Test
  void theCinIsFoundByItsHashEvenWhenPrintedWithSpacesAndNeverComparedAsALooseNumber() {
    assertThat(id("republique tunisienne", "N° 01234567").cinFound()).isTrue();
    assertThat(id("republique tunisienne", "N° 0123 4567").cinFound()).isTrue();
    assertThat(id("republique tunisienne", "N° 11111111", "tel 20123456").cinFound()).isFalse();
    assertThat(id("republique tunisienne", "012345678").cinFound()).isFalse(); // nine digits: not a CIN
  }

  @Test
  void aStudentCardNeedsItsWordsOrTheSchoolPlusOneWord() {
    assertThat(student("Carte étudiant", "Année universitaire 2026").looksLikeCard()).isTrue();
    assertThat(student("ISTICOM Sousse", "Etudiant").looksLikeCard()).isTrue();
    assertThat(student("ISTICOM Sousse").looksLikeCard()).isFalse();
    assertThat(student("بطاقة الطالب", "جامعة سوسة").looksLikeCard()).isTrue();
    assertThat(student("Etudiant").cinFound()).isNull();
  }

  @Test
  void theBackOfTheCardIsNotJudged() {
    assertThat(CardCheck.read(DocumentKind.CIN_BACK, List.of("anything"), "A B", "S", c -> false).looksLikeCard()).isTrue();
  }
}
