package tn.lanci.identity.auth.infra.mail;

import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import tn.lanci.platform.mail.EmailRequest;
import tn.lanci.platform.outbox.EventPublisher;
import tn.lanci.platform.outbox.OutboxEvent;

/**
 * Fallback delivery step: sends the email directly over SMTP from identity-service. Used only when
 * {@code lanci.mail.transport=smtp} (the default for local runs without RabbitMQ). With
 * {@code lanci.mail.transport=rabbit} the email goes through notification-service instead.
 */
@Component
@ConditionalOnProperty(name = "lanci.mail.transport", havingValue = "smtp", matchIfMissing = true)
public class SmtpEventPublisher implements EventPublisher {

  private final JavaMailSender mailSender;
  private final EmailTemplateRenderer renderer;
  private final MailRateLimiter limiter;
  private final EmailRequestMapper mapper;
  private final String from;
  private final String fromName;

  SmtpEventPublisher(JavaMailSender mailSender, EmailTemplateRenderer renderer,
      MailRateLimiter limiter, EmailRequestMapper mapper,
      @Value("${lanci.mail.from:no-reply@lanci.tn}") String from,
      @Value("${lanci.mail.from-name:LANCI}") String fromName) {
    this.mailSender = mailSender;
    this.renderer = renderer;
    this.limiter = limiter;
    this.mapper = mapper;
    this.from = from;
    this.fromName = fromName;
  }

  @Override
  public void deliver(OutboxEvent event) throws Exception {
    EmailRequest request = mapper.map(event).orElse(null);
    if (request == null) {
      return;
    }
    limiter.acquire();
    var rendered = renderer.render(request.template(), request.locale(), request.firstName(), request.url(), request.details());

    MimeMessage message = mailSender.createMimeMessage();
    MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
    helper.setFrom(from, fromName);
    helper.setTo(request.to());
    helper.setSubject(rendered.subject());
    helper.setText(rendered.text(), rendered.html());
    mailSender.send(message);
  }
}
