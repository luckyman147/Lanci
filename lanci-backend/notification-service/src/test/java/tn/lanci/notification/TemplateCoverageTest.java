package tn.lanci.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Every email the platform can send exists in every language, and the texts that take values show them. */
class TemplateCoverageTest {

  private static final List<String> LANGUAGES = List.of("fr", "en", "ar");
  private static final List<String> PLAIN = List.of("confirm", "reset", "invite", "approved", "rejected",
      "suspended", "reactivated");
  private static final List<String> WITH_VALUES = List.of("application", "accepted", "chat", "delivered", "changes",
      "completed", "hidden", "removed", "restored");

  private final EmailTemplateRenderer renderer = new EmailTemplateRenderer();

  @Test
  void everyPlainEmailHasASubjectAndTextInEveryLanguage() {
    for (String lang : LANGUAGES) {
      for (String template : PLAIN) {
        var mail = renderer.render(template, lang, "Sara", "https://app.lanci.tn/x");
        assertThat(mail.subject()).as(template + " " + lang).isNotBlank().doesNotContain("{");
        assertThat(mail.html()).as(template + " " + lang).contains("https://app.lanci.tn/x");
      }
    }
  }

  @Test
  void everyEmailWithValuesShowsThem_andKeepsNoPlaceholder() {
    for (String lang : LANGUAGES) {
      for (String template : WITH_VALUES) {
        var mail = renderer.render(template, lang, "Sara", "https://app.lanci.tn/x", List.of("Logo cafe", "Ali"));
        assertThat(mail.subject() + mail.text()).as(template + " " + lang).contains("Logo cafe").doesNotContain("{");
      }
    }
  }
}
