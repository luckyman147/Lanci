package tn.lanci.platform.mail;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

/**
 * Exchanges, queues and bindings of the email flow. Both the sender and notification-service declare
 * them (RabbitMQ accepts identical declarations), so a message is never lost because the reader has not
 * started yet. Needs spring-amqp on the classpath of the service that calls it.
 */
public final class MailTopology {

  private MailTopology() {}

  public static Declarables declarables() {
    DirectExchange exchange = new DirectExchange(EmailRequest.EXCHANGE, true, false);
    DirectExchange dead = new DirectExchange(EmailRequest.DEAD_EXCHANGE, true, false);
    Queue queue = QueueBuilder.durable(EmailRequest.QUEUE)
        .withArgument("x-dead-letter-exchange", EmailRequest.DEAD_EXCHANGE)
        .withArgument("x-dead-letter-routing-key", EmailRequest.DEAD_QUEUE).build();
    Queue failed = QueueBuilder.durable(EmailRequest.DEAD_QUEUE).build();
    Binding main = BindingBuilder.bind(queue).to(exchange).with(EmailRequest.ROUTING_KEY);
    Binding deadBinding = BindingBuilder.bind(failed).to(dead).with(EmailRequest.DEAD_QUEUE);
    return new Declarables(exchange, dead, queue, failed, main, deadBinding);
  }
}
