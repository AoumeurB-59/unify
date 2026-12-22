package fr.unify.identity.infrastructure.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Chaîne de sécurité dédiée au canal interne des événements d'authentification (ADR 0034) :
 * authentification par secret de service uniquement, sans jeton utilisateur ni session. Les appels
 * sans secret ou avec un mauvais secret sont refusés en 401.
 */
@Configuration
@EnableConfigurationProperties(AuthEventsProperties.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class AuthEventsSecurityConfiguration {

  private static final String INTERNAL_AUTH_EVENTS_PATH = "/api/v1/internal/auth-events";
  private static final String UNAUTHORIZED_BODY =
      "{\"code\":\"ACCESS_DENIED\",\"message\":\"Secret de service invalide ou absent.\","
          + "\"details\":[]}";

  @Bean
  @Order(1)
  SecurityFilterChain authEventsSecurityFilterChain(
      HttpSecurity http, AuthEventsProperties properties) throws Exception {
    Objects.requireNonNull(properties, "properties");
    http.securityMatcher(INTERNAL_AUTH_EVENTS_PATH, INTERNAL_AUTH_EVENTS_PATH + "/**")
        .csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(authorization -> authorization.anyRequest().authenticated())
        .addFilterBefore(
            new ServiceSecretAuthenticationFilter(properties.secret()),
            UsernamePasswordAuthenticationFilter.class)
        .exceptionHandling(exceptionHandling ->
            exceptionHandling.authenticationEntryPoint(
                (request, response, exception) -> writeUnauthorized(response)));
    return http.build();
  }

  private static void writeUnauthorized(HttpServletResponse response) throws IOException {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.getWriter().write(UNAUTHORIZED_BODY);
  }
}
