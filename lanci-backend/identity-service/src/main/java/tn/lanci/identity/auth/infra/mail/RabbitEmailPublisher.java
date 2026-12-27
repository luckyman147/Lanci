package tn.lanci.identity.auth.infra.mail;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import tn.lanci.platform.events.DomainEvent;
import tn.lanci.platform.events.EventTopology;
import tn.lanci.platform.mail.EmailRequest;
import tn.lanci.platform.mail.MailTopology;
import tn.lanci.platform.outbox.EventPublisher;
import tn.lanci.platform.outbox.OutboxEvent;

/**
 * Delivery step when {@code lanci.mail.transport=rabbit}: hands the email request to RabbitMQ and waits for
 * the confirmation of the broker, so the outbox row is marked SENT only once the message is safely queued.
 * notification-service reads the queue and sends the mail.
 */
@Component
@ConditionalOnProperty(name = "lanci.mail.transport", havingValue = "rabbit")
public class RabbitEmailPublisher implements EventPublisher {

  private final RabbitTemplate rabbit;
  private final EmailRequestMapper mapper;
  private final ObjectMapper json;

  RabbitEmailPublisher(RabbitTemplate rabbit, EmailRequestMapper mapper, ObjectMapper json) {
    this.rabbit = rabbit;
    this.mapper = mapper;
    this.json = json;
  }

  @Override
  public void deliver(OutboxEvent event) {
    EmailRequest request = mapper.map(event).orElse(null);
    if (request == null) {
      return;
    }
    // a suspension is also a fact the marketplace acts on (it hides the opportunities of a suspended business)
    DomainEvent fact = DomainEvent.USER_SUSPENDED.equals(event.type()) || DomainEvent.USER_REACTIVATED.equals(event.type())
        ? new DomainEvent(event.id(), event.type(), event.occurredAt(), event.traceId(),
            json.convertValue(event.data(), new TypeReference<Map<String, Object>>() {}))
        : companyDecision(event);
    rabbit.invoke(operations -> {
      if (fact != null) {
        operations.convertAndSend(DomainEvent.EXCHANGE, fact.type(), fact);
      }
      operations.convertAndSend(EmailRequest.EXCHANGE, EmailRequest.ROUTING_KEY, request);
      operations.waitForConfirmsOrDie(TimeUnit.SECONDS.toMillis(5));
      return true;
    });
  }

  /** What marketplace needs of a company decision: who, what, until when. Nothing personal. */
  private DomainEvent companyDecision(OutboxEvent event) {
    if (!DomainEvent.COMPANY_VERIFICATION_DECIDED.equals(event.type())) {
      return null;
    }
    Map<String, Object> data = new java.util.HashMap<>();
    data.put("ownerId", event.data().path("ownerId").asText());
    data.put("decision", event.data().path("decision").asText());
    if (event.data().hasNonNull("validUntil")) {
      data.put("validUntil", event.data().path("validUntil").asText());
    }
    return new DomainEvent(event.id(), event.type(), event.occurredAt(), event.traceId(), data);
  }

  @Configuration
  @ConditionalOnProperty(name = "lanci.mail.transport", havingValue = "rabbit")
  static class Wiring {

    @Bean
    MessageConverter emailMessageConverter() {
      // what is read is built only from these packages, whatever type name the sender wrote
      Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
      DefaultJackson2JavaTypeMapper types = new DefaultJackson2JavaTypeMapper();
      types.setTrustedPackages("tn.lanci.platform.mail", "tn.lanci.platform.events");
      converter.setClassMapper(types);
      converter.setAlwaysConvertToInferredType(true);
      return converter;
    }

    @Bean
    Declarables eventTopology() {
      return EventTopology.declarables();
    }

    @Bean
    Declarables mailTopology() {
      return MailTopology.declarables();
    }
  }
}
