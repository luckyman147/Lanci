package tn.lanci.platform.security.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tn.lanci.platform.security.guard.FreshTokenGuard;

@Configuration
public class FreshTokenMvcConfig implements WebMvcConfigurer {

  private final FreshTokenGuard guard;

  public FreshTokenMvcConfig(FreshTokenGuard guard) {
    this.guard = guard;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(guard);
  }
}
