package tn.lanci.notification;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import tn.lanci.platform.mail.EmailRequest;

/**
 * Reads email requests from the queue and sends them. A failure throws, so RabbitMQ retries with a delay
 * and, when the retries run out, moves the message to the failed queue. Nothing is logged about the
 * recipient or the link: both are personal, and the link holds a one-time token.
 */
@Component
class EmailListener {

  private static final Logger LOG = LoggerFactory.getLogger(EmailListener.class);

  private final JavaMailSender mailSender;
  private final EmailTemplateRenderer renderer;
  private final MailRateLimiter limiter;
  private final String from;
  private final String fromName;

  EmailListener(JavaMailSender mailSender, EmailTemplateRenderer renderer, MailRateLimiter limiter,
      @Value("${lanci.mail.from}") String from, @Value("${lanci.mail.from-name:LANCI}") String fromName) {
    this.mailSender = mailSender;
    this.renderer = renderer;
    this.limiter = limiter;
    this.from = from;
    this.fromName = fromName;
  }

  @RabbitListener(queues = EmailRequest.QUEUE)
  void onRequest(EmailRequest request) throws Exception {
    limiter.acquire();
    var rendered = renderer.render(request.template(), request.locale(), request.firstName(), request.url(), request.details());

    MimeMessage message = mailSender.createMimeMessage();
    MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
    helper.setFrom(from, fromName);
    helper.setTo(request.to());
    // text written by users ends up in the subject: no line breaks or control characters, so no extra headers
    helper.setSubject(rendered.subject().replaceAll("[\\p{Cntrl}]+", " ").trim());
    helper.setText(rendered.text(), rendered.html());
    // the logo travels inside the message (cid), so it shows without "load images" tricks or a public URL
    helper.addInline("lanci-logo", new ClassPathResource("mail/logo.png"), "image/png");
    mailSender.send(message);
    LOG.info("Email sent (template {})", request.template());
  }
}
