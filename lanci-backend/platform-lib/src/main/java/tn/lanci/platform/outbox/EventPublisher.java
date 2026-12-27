package tn.lanci.platform.outbox;

/**
 * Delivery step of the outbox. Swapping the implementation (SMTP now, HTTP to platform-service later,
 * RabbitMQ in month 2) must not change any producer.
 */
public interface EventPublisher {

  void deliver(OutboxEvent event) throws Exception;
}
