package tn.lanci.notification;

import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.lanci.platform.events.EventTopology;
import tn.lanci.platform.mail.EmailRequest;
import tn.lanci.platform.mail.MailTopology;

@Configuration
class RabbitConfig {

  /** Same queues and bindings the senders declare, so it does not matter who starts first. */
  @Bean
  Declarables mailTopology() {
    return MailTopology.declarables();
  }

  /** Business events (application received, ...) arrive here. */
  @Bean
  Declarables eventTopology() {
    return EventTopology.declarables();
  }

  /**
   * JSON in and out. Whatever type name the sender wrote in the message header, it is read as an
   * {@link EmailRequest}: a message cannot make this service build any other class.
   */
  @Bean
  MessageConverter emailMessageConverter() {
    Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
    DefaultJackson2JavaTypeMapper types = new DefaultJackson2JavaTypeMapper();
    types.setTrustedPackages("tn.lanci.platform.mail", "tn.lanci.platform.events");
    converter.setClassMapper(types);
    converter.setAlwaysConvertToInferredType(true);
    return converter;
  }
}
