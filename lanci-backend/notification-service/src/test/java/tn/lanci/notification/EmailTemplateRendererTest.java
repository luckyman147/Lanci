package tn.lanci.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class EmailTemplateRendererTest {

  private final EmailTemplateRenderer renderer = new EmailTemplateRenderer();

  @Test
  void fillsEveryPlaceholderAndEscapesTheValues() {
    var mail = renderer.render("confirm", "en", "<b>Sara</b>", "https://app.example/c?token=a&b=1");

    assertThat(mail.html()).doesNotContain("{{").contains("cid:lanci-logo", "dir=\"ltr\"")
        .contains("&lt;b&gt;Sara&lt;/b&gt;").contains("token=a&amp;b=1");
    assertThat(mail.text()).contains("https://app.example/c?token=a&b=1");
  }

  @Test
  void arabicIsRightToLeft() {
    var mail = renderer.render("reset", "ar", "سارة", "https://app.example/r");

    assertThat(mail.html()).contains("dir=\"rtl\"", "align=\"right\"").doesNotContain("{{");
  }

  /** Writes a preview with the logo as a file, for looking at the design in a browser. */
  @Test
  void writesPreviewFiles() throws Exception {
    Path out = Path.of("target/mail-preview");
    Files.createDirectories(out);
    String logo = "data:image/png;base64," + java.util.Base64.getEncoder()
        .encodeToString(Files.readAllBytes(Path.of("src/main/resources/mail/logo.png")));
    for (String lang : new String[] {"fr", "en", "ar"}) {
      var mail = renderer.render("confirm", lang, "Iyed", "https://app.lanci.tn/confirm-email?token=Xk3b9...");
      Files.writeString(out.resolve("confirm-" + lang + ".html"), mail.html().replace("cid:lanci-logo", logo));
    }
  }
}
