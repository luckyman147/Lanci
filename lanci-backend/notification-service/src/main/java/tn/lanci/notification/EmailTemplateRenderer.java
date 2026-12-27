package tn.lanci.notification;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Builds the subject, HTML and plain-text bodies of an email in the user's language. The HTML is
 * one file with {{placeholders}}; every value is HTML-escaped before it is inserted.
 */
@Component
class EmailTemplateRenderer {

  /** @param html the full HTML page, @param text the same content for mail clients without HTML */
  record Rendered(String subject, String html, String text) {}

  private final String page;
  private final ResourceBundleMessageSource messages = new ResourceBundleMessageSource();

  EmailTemplateRenderer() {
    messages.setBasename("mail/mail-messages");
    messages.setDefaultEncoding("UTF-8");
    try {
      page = new String(new ClassPathResource("mail/action.html").getInputStream().readAllBytes(),
          StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read the email template", e);
    }
  }

  /** @param template confirm, reset, invite, approved or rejected; the message keys are {@code <template>.subject} etc. */
  Rendered render(String template, String locale, String firstName, String url) {
    return render(template, locale, firstName, url, java.util.List.of());
  }

  /** @param details values for {0}, {1}, ... in the subject and intro of the template */
  Rendered render(String template, String locale, String firstName, String url, java.util.List<String> details) {
    // no arguments: MessageFormat is then not applied, so plain texts keep their apostrophes
    Object[] args = details == null || details.isEmpty() ? null : details.toArray();
    Locale lang = Locale.forLanguageTag(locale == null ? "fr" : locale);
    String subject = messages.getMessage(template + ".subject", args, lang);
    String greeting = messages.getMessage("greeting", new Object[] {firstName}, lang);
    String intro = messages.getMessage(template + ".intro", args, lang);
    String action = messages.getMessage(template + ".action", null, lang);
    String ignore = messages.getMessage("ignore", null, lang);
    String footer = messages.getMessage("footer", null, lang);
    String fallback = messages.getMessage("fallback", null, lang);
    boolean rtl = "ar".equals(lang.getLanguage());

    Map<String, String> values = Map.ofEntries(
        Map.entry("lang", lang.getLanguage()), Map.entry("dir", rtl ? "rtl" : "ltr"),
        Map.entry("start", rtl ? "right" : "left"), Map.entry("fallback", fallback),
        Map.entry("subject", subject), Map.entry("greeting", greeting), Map.entry("intro", intro),
        Map.entry("actionLabel", action), Map.entry("url", url), Map.entry("ignore", ignore),
        Map.entry("footer", footer));
    String html = page;
    for (Map.Entry<String, String> value : values.entrySet()) {
      html = html.replace("{{" + value.getKey() + "}}", HtmlUtils.htmlEscape(value.getValue()));
    }
    String text = String.join("\n\n", greeting, intro, action + ": " + url, ignore, footer);
    return new Rendered(subject, html, text);
  }
}
