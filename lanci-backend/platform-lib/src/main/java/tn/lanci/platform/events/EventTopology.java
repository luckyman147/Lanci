package tn.lanci.platform.events;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

/**
 * Exchange and queues of the business events. The sender and the reader both declare them (identical
 * declarations are accepted), so no event is lost because the reader started later. Needs spring-amqp.
 */
public final class EventTopology {

  private EventTopology() {}

  public static Declarables declarables() {
    TopicExchange exchange = new TopicExchange(DomainEvent.EXCHANGE, true, false);
    DirectExchange dead = new DirectExchange(DomainEvent.DEAD_EXCHANGE, true, false);
    Queue applicationReceived = QueueBuilder.durable(DomainEvent.APPLICATION_RECEIVED_QUEUE)
        .withArgument("x-dead-letter-exchange", DomainEvent.DEAD_EXCHANGE)
        .withArgument("x-dead-letter-routing-key", DomainEvent.DEAD_QUEUE).build();
    Queue failed = QueueBuilder.durable(DomainEvent.DEAD_QUEUE).build();
    Binding toNotification =
        BindingBuilder.bind(applicationReceived).to(exchange).with(DomainEvent.APPLICATION_RECEIVED);
    Binding deadBinding = BindingBuilder.bind(failed).to(dead).with(DomainEvent.DEAD_QUEUE);
    Queue accepted = deadLettered(DomainEvent.APPLICATION_ACCEPTED_QUEUE);
    Queue chat = deadLettered(DomainEvent.CHAT_MESSAGE_QUEUE);
    Queue delivered = deadLettered(DomainEvent.JOB_DELIVERED_QUEUE);
    Queue changes = deadLettered(DomainEvent.JOB_CHANGES_REQUESTED_QUEUE);
    Queue completed = deadLettered(DomainEvent.JOB_COMPLETED_QUEUE);
    Queue userStatus = deadLettered(DomainEvent.USER_STATUS_QUEUE);
    Queue auditQueue = deadLettered(DomainEvent.AUDIT_QUEUE);
    Queue moderated = deadLettered(DomainEvent.OPPORTUNITY_MODERATED_QUEUE);
    Queue companyVerification = deadLettered(DomainEvent.COMPANY_VERIFICATION_QUEUE);
    java.util.List<org.springframework.amqp.core.Declarable> inbox = new java.util.ArrayList<>();
    inbox.add(companyVerification);
    inbox.add(BindingBuilder.bind(companyVerification).to(exchange).with(DomainEvent.COMPANY_VERIFICATION_DECIDED));
    for (String key : DomainEvent.INBOX_KEYS) {
      Queue queue = deadLettered(DomainEvent.INBOX_QUEUE_PREFIX + key);
      inbox.add(queue);
      inbox.add(BindingBuilder.bind(queue).to(exchange).with(key));
    }
    java.util.List<org.springframework.amqp.core.Declarable> all = new java.util.ArrayList<>(java.util.List.of(
        exchange, dead, applicationReceived, failed, toNotification, deadBinding, accepted,
        userStatus, BindingBuilder.bind(userStatus).to(exchange).with(DomainEvent.USER_SUSPENDED),
        BindingBuilder.bind(userStatus).to(exchange).with(DomainEvent.USER_REACTIVATED), auditQueue,
        BindingBuilder.bind(auditQueue).to(exchange).with(DomainEvent.AUDIT_RECORDED), moderated,
        BindingBuilder.bind(moderated).to(exchange).with(DomainEvent.OPPORTUNITY_MODERATED),
        BindingBuilder.bind(accepted).to(exchange).with(DomainEvent.APPLICATION_ACCEPTED), chat,
        BindingBuilder.bind(chat).to(exchange).with(DomainEvent.CHAT_MESSAGE), delivered,
        BindingBuilder.bind(delivered).to(exchange).with(DomainEvent.JOB_DELIVERED), changes,
        BindingBuilder.bind(changes).to(exchange).with(DomainEvent.JOB_CHANGES_REQUESTED), completed,
        BindingBuilder.bind(completed).to(exchange).with(DomainEvent.JOB_COMPLETED)));
    all.addAll(inbox);
    return new Declarables(all);
  }

  private static Queue deadLettered(String name) {
    return QueueBuilder.durable(name).withArgument("x-dead-letter-exchange", DomainEvent.DEAD_EXCHANGE)
        .withArgument("x-dead-letter-routing-key", DomainEvent.DEAD_QUEUE).build();
  }
}
