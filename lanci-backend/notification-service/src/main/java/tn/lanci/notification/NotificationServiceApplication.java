package tn.lanci.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.security.servlet.ManagementWebSecurityAutoConfiguration;

/**
 * notification-service: reads email requests from RabbitMQ and sends them (Gmail SMTP in dev and staging).
 * It owns no database and has no public endpoint besides the health check, so the security and datasource
 * auto-configuration that platform-lib brings along is switched off. From platform-lib it takes only the
 * message contract, the trace id, the clock and the Consul registration.
 */
@SpringBootApplication(
    scanBasePackages = {"tn.lanci.notification", "tn.lanci.platform.time", "tn.lanci.platform.discovery"},
    exclude = {DataSourceAutoConfiguration.class, SecurityAutoConfiguration.class,
        UserDetailsServiceAutoConfiguration.class, OAuth2ResourceServerAutoConfiguration.class,
        ManagementWebSecurityAutoConfiguration.class})
public class NotificationServiceApplication {

  public static void main(String[] args) {
    SpringApplication.run(NotificationServiceApplication.class, args);
  }
}
