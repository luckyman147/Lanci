package tn.lanci.identity.auth.infra.security.password;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tn.lanci.identity.auth.app.port.security.SecurityPorts.CommonPasswordList;

/** Passwords everyone tries first, loaded once from the classpath (lower case, one per line). */
@Component
public class ResourceCommonPasswordList implements CommonPasswordList {

  private final Set<String> common;

  ResourceCommonPasswordList() {
    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
        new ClassPathResource("passwords/common-passwords.txt").getInputStream(),
        StandardCharsets.UTF_8))) {
      common = reader.lines().map(String::trim)
          .filter(line -> !line.isEmpty() && !line.startsWith("#"))
          .collect(Collectors.toUnmodifiableSet());
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read the common password list", e);
    }
  }

  @Override
  public boolean contains(String lowerCasePassword) {
    return common.contains(lowerCasePassword);
  }
}
