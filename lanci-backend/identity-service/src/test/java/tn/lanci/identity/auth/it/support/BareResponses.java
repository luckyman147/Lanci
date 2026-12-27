package tn.lanci.identity.auth.it.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * The integration tests were written against the bodies the API had before the response envelope, so every request
 * of theirs asks for the bare format. {@code EnvelopeIT} sends its own header and tests the envelope itself.
 */
@TestConfiguration
public class BareResponses {

  @Bean
  MockMvcBuilderCustomizer bareResponseBodies() {
    return builder -> builder.defaultRequest(MockMvcRequestBuilders.get("/").header("X-Response-Format", "raw"));
  }
}
