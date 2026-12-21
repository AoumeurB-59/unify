package fr.unify.identity.infrastructure.security;

import fr.unify.identity.application.CurrentSubjectPort;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Lit le sujet Keycloak {@code sub} de l'utilisateur authentifié courant depuis le contexte Spring
 * Security (JWT resource server, ADR 0034).
 */
@Component
public class SecurityContextCurrentSubjectAdapter implements CurrentSubjectPort {

  private static final String ANONYMOUS_USER = "anonymousUser";

  @Override
  public Optional<String> currentSubject() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !authentication.isAuthenticated()) {
      return Optional.empty();
    }
    String name = authentication.getName();
    if (name == null || name.isBlank() || ANONYMOUS_USER.equals(name)) {
      return Optional.empty();
    }
    return Optional.of(name);
  }
}
