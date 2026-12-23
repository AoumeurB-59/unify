package fr.unify.shared.infrastructure.security;

import fr.unify.shared.application.SessionRevocationPort;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Refuse les jetons émis avant ou à la seconde de la dernière révocation des sessions du sujet
 * (401), afin que la révocation à distance coupée via l'API Admin Keycloak prenne effet
 * immédiatement sur les accès déjà émis. Sans authentification JWT ni révocation enregistrée, la
 * requête poursuit son chemin.
 */
final class SessionRevocationFilter extends OncePerRequestFilter {

  static final String SESSION_REVOKED_MESSAGE = "Session révoquée.";
  private static final String INVALID_TOKEN_CHALLENGE =
      "Bearer error=\"invalid_token\", error_description=\"Session révoquée\"";

  private final SessionRevocationPort revocations;

  SessionRevocationFilter(SessionRevocationPort revocations) {
    this.revocations = Objects.requireNonNull(revocations, "revocations");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null
        && authentication.getPrincipal() instanceof Jwt jwt
        && isRevoked(jwt)) {
      SecurityContextHolder.clearContext();
      writeUnauthorized(response);
      return;
    }
    filterChain.doFilter(request, response);
  }

  private boolean isRevoked(Jwt jwt) {
    String subject = jwt.getSubject();
    Instant issuedAt = jwt.getIssuedAt();
    if (subject == null || issuedAt == null) {
      return false;
    }
    return revocations
        .revokedAt(subject)
        .map(revokedAt -> !issuedAt.isAfter(revokedAt))
        .orElse(false);
  }

  private static void writeUnauthorized(HttpServletResponse response) throws IOException {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setHeader(HttpHeaders.WWW_AUTHENTICATE, INVALID_TOKEN_CHALLENGE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response
        .getWriter()
        .write(
            "{\"code\":\"UNAUTHENTICATED\",\"message\":\""
                + SESSION_REVOKED_MESSAGE
                + "\",\"details\":[]}");
  }
}
