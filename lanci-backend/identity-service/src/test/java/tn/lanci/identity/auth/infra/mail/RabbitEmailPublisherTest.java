package tn.lanci.identity.auth.infra.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitOperations;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tn.lanci.identity.auth.app.config.AuthProperties;
import tn.lanci.platform.mail.EmailRequest;
import tn.lanci.platform.outbox.OutboxEvent;

class RabbitEmailPublisherTest {

  private final ObjectMapper json = new ObjectMapper();
  private final RabbitTemplate rabbit = mock(RabbitTemplate.class);

  private EmailRequestMapper mapper() {
    AuthProperties props = mock(AuthProperties.class);
    org.mockito.Mockito.when(props.webBaseUrl()).thenReturn("https://app.example");
    return new EmailRequestMapper(props, mock(tn.lanci.identity.auth.app.preferences.AccountPreferences.class));
  }

  private OutboxEvent event(String type) throws Exception {
    return new OutboxEvent(UUID.randomUUID(), type,
        json.readTree("{\"email\":\"a@example.com\",\"firstName\":\"Sara\",\"locale\":\"en\"}"),
        json.readTree("{\"token\":\"t o+k\"}"), Instant.now(), "trace", 0);
  }

  @Test
  void mapsAnEventToAnEmailRequestWithTheEncodedLink() throws Exception {
    EmailRequest request = mapper().map(event("user.registered")).orElseThrow();

    assertThat(request.to()).isEqualTo("a@example.com");
    assertThat(request.template()).isEqualTo("confirm");
    assertThat(request.locale()).isEqualTo("en");
    assertThat(request.url()).isEqualTo("https://app.example/confirm-email?token=t+o%2Bk");
  }

  @Test
  void anEventWithoutEmailSendsNothing() throws Exception {
    new RabbitEmailPublisher(rabbit, mapper(), new com.fasterxml.jackson.databind.ObjectMapper()).deliver(event("something.else"));

    verify(rabbit, never()).invoke(any(RabbitOperations.OperationsCallback.class));
  }
}
