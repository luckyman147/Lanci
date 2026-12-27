package tn.lanci.identity.auth.infra.mail;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.config.AuthProperties;
import tn.lanci.identity.auth.app.preferences.AccountPreferences;
import tn.lanci.identity.auth.domain.preferences.NotificationCategory;
import tn.lanci.platform.mail.EmailRequest;
import tn.lanci.platform.outbox.OutboxEvent;

/** Turns an outbox event of this service into the email it asks for (template, language, link). */
@Component
class EmailRequestMapper {

  private static final Logger LOG = LoggerFactory.getLogger(EmailRequestMapper.class);

  private static final String DECIDED = "verification.decided";
  private static final String SECOND_FACTOR_CODE = "user.second-factor-code";
  private static final String COMPANY_DECIDED = "company.verification-decided";

  /** event type -> {template, page that consumes the token} */
  private static final Map<String, String[]> MAILS = Map.of(
      "user.registered", new String[] {"confirm", "/confirm-email"},
      "user.confirmation-resent", new String[] {"confirm", "/confirm-email"},
      "user.password-reset-requested", new String[] {"reset", "/reset-password"},
      "user.staff-invited", new String[] {"invite", "/reset-password"});

  private final AuthProperties props;
  private final AccountPreferences preferences;

  EmailRequestMapper(AuthProperties props, AccountPreferences preferences) {
    this.props = props;
    this.preferences = preferences;
  }

  /** Empty when the event type has no email. */
  Optional<EmailRequest> map(OutboxEvent event) {
    String template;
    String url;
    java.util.List<String> details = java.util.List.of();
    if (SECOND_FACTOR_CODE.equals(event.type())) {
      // the one-time code of the second sign-in step travels in the text; the button only opens the sign-in page
      String code = event.secrets().path("code").asText("");
      if (code.isEmpty()) {
        throw new IllegalStateException("Event has no code to send");
      }
      template = "otp";
      url = props.webBaseUrl() + "/sign-in";
      details = java.util.List.of(code);
    } else if ("user.suspended".equals(event.type()) || "user.reactivated".equals(event.type())) {
      // no secret: the person is told, and a reactivated one is sent to the sign-in page
      boolean suspended = "user.suspended".equals(event.type());
      template = suspended ? "suspended" : "reactivated";
      url = props.webBaseUrl() + (suspended ? "" : "/sign-in");
    } else if (COMPANY_DECIDED.equals(event.type())) {
      if (companyMuted(event)) {
        return Optional.empty(); // the owner turned verification emails off
      }
      template = "APPROVED".equals(event.data().path("decision").asText()) ? "company_approved" : "company_rejected";
      url = props.webBaseUrl() + "/app/company/verification";
      details = java.util.List.of(event.data().path("legalName").asText(""));
    } else if (DECIDED.equals(event.type())) {
      if (verificationMuted(event)) {
        return Optional.empty(); // the student turned these emails off
      }
      // the verification result carries no secret: the link just opens the status page
      template = "APPROVED".equals(event.data().path("decision").asText()) ? "approved" : "rejected";
      url = props.webBaseUrl() + "/app/verification";
    } else {
      String[] mail = MAILS.get(event.type());
      if (mail == null) {
        LOG.warn("No email is defined for event type {}", event.type());
        return Optional.empty();
      }
      String token = event.secrets().path("token").asText("");
      if (token.isEmpty()) {
        throw new IllegalStateException("Event has no token to send");
      }
      template = mail[0];
      url = props.webBaseUrl() + mail[1] + "?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }
    return Optional.of(new EmailRequest(event.data().path("email").asText(), template,
        event.data().path("locale").asText("fr"), event.data().path("firstName").asText(""), url, details));
  }

  private boolean companyMuted(OutboxEvent event) {
    try {
      java.util.UUID owner = java.util.UUID.fromString(event.data().path("ownerId").asText());
      return preferences.mutedOf(owner).contains(NotificationCategory.VERIFICATION);
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private boolean verificationMuted(OutboxEvent event) {
    try {
      java.util.UUID student = java.util.UUID.fromString(event.data().path("studentId").asText());
      return preferences.mutedOf(student).contains(NotificationCategory.VERIFICATION);
    } catch (IllegalArgumentException e) {
      return false; // no usable id: send it
    }
  }
}
