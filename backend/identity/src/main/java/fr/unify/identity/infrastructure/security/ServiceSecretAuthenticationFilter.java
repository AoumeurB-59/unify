package fr.unify.identity.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authentifie l'appelant du canal interne par le secret de service partagé avec le listener SPI
 * Keycloak (en-tête {@code X-Unify-Service-Secret}, comparaison à temps constant). En l'absence de
 * secret configuré, le filtre refuse tout appel (échec fermé).
 */
final class ServiceSecretAuthenticationFilter extends OncePerRequestFilter {

  static final String HEADER = "X-Unify-Service-Secret";
  private static final String PRINCIPAL = "keycloak-spi";

  private final byte[] expectedSecret;

  ServiceSecretAuthenticationFilter(String secret) {
    this.expectedSecret =
        secret == null || secret.isBlank() ? null : secret.getBytes(StandardCharsets.UTF_8);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String provided = request.getHeader(HEADER);
    if (matches(provided)) {
      UsernamePasswordAuthenticationToken authentication =
          new UsernamePasswordAuthenticationToken(
              PRINCIPAL, null, List.of(new SimpleGrantedAuthority("ROLE_SERVICE")));
      SecurityContext context = SecurityContextHolder.createEmptyContext();
      context.setAuthentication(authentication);
      SecurityContextHolder.setContext(context);
    }
    filterChain.doFilter(request, response);
  }

  private boolean matches(String provided) {
    if (expectedSecret == null || provided == null || provided.isBlank()) {
      return false;
    }
    return MessageDigest.isEqual(expectedSecret, provided.getBytes(StandardCharsets.UTF_8));
  }
}
