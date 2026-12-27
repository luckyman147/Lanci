package tn.lanci.marketplace.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tn.lanci.marketplace.domain.portfolio.CvRules;

class CvRulesTest {

  @Test
  void aPdfIsRecognisedByItsContentNotItsName() {
    assertThat(CvRules.isPdf("%PDF-1.7 rest".getBytes(StandardCharsets.US_ASCII))).isTrue();
    assertThat(CvRules.isPdf("<html>".getBytes(StandardCharsets.US_ASCII))).isFalse();
    assertThat(CvRules.isPdf(new byte[0])).isFalse();
  }

  @Test
  void theNameIsCleanedOfPathsAndOddCharacters() {
    assertThat(CvRules.safeName("..\\..\\evil/../cv<script>.pdf")).isEqualTo("cvscript.pdf");
    assertThat(CvRules.safeName("C:\\Users\\me\\resume.pdf")).isEqualTo("resume.pdf");
    assertThat(CvRules.safeName(null)).isEqualTo("cv.pdf");
    assertThat(CvRules.safeName("resume")).isEqualTo("resume.pdf");
    assertThat(CvRules.safeName("x".repeat(200) + ".pdf")).hasSize(80).endsWith(".pdf");
  }
}
