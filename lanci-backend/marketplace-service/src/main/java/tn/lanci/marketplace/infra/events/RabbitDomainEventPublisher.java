package tn.lanci.marketplace.infra.events;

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
import tn.lanci.platform.outbox.EventPublisher;
import tn.lanci.platform.outbox.OutboxEvent;

/**
 * Hands each outbox event to RabbitMQ (exchange lanci.events, routing key = event type) and waits for the
 * confirmation of the broker, so a row is marked SENT only once the message is safely queued.
 */
@Component
@ConditionalOnProperty(name = "lanci.events.transport", havingValue = "rabbit")
public class RabbitDomainEventPublisher implements EventPublisher {

  private final RabbitTemplate rabbit;
  private final ObjectMapper json;

  RabbitDomainEventPublisher(RabbitTemplate rabbit, ObjectMapper json) {
    this.rabbit = rabbit;
    this.json = json;
  }

  @Override
  public void deliver(OutboxEvent event) {
    DomainEvent message = new DomainEvent(event.id(), event.type(), event.occurredAt(), event.traceId(),
        json.convertValue(event.data(), new TypeReference<Map<String, Object>>() {}));
    rabbit.invoke(operations -> {
      operations.convertAndSend(DomainEvent.EXCHANGE, event.type(), message);
      operations.waitForConfirmsOrDie(TimeUnit.SECONDS.toMillis(5));
      return true;
    });
  }

  @Configuration
  @ConditionalOnProperty(name = "lanci.events.transport", havingValue = "rabbit")
  static class Wiring {

    @Bean
    MessageConverter eventMessageConverter() {
      // what is read (user status events) is built only from our own event types
      Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
      DefaultJackson2JavaTypeMapper types = new DefaultJackson2JavaTypeMapper();
      types.setTrustedPackages("tn.lanci.platform.events");
      converter.setClassMapper(types);
      converter.setAlwaysConvertToInferredType(true);
      return converter;
    }

    @Bean
    Declarables eventTopology() {
      return EventTopology.declarables();
    }
  }
}
