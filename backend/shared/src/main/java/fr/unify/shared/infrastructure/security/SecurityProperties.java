package fr.unify.shared.infrastructure.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "unify.security")
public record SecurityProperties(Cors cors) {

  public record Cors(List<String> allowedOrigins) {}
}
