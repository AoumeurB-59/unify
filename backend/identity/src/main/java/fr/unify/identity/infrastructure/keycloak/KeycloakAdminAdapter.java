package fr.unify.identity.infrastructure.keycloak;

import fr.unify.identity.application.IdentityProviderPort;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

/** Adaptateur de l'API Admin Keycloak (ADR 0034). */
public class KeycloakAdminAdapter implements IdentityProviderPort {

  private static final String CONFIGURE_TOTP = "CONFIGURE_TOTP";
  private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
      new ParameterizedTypeReference<>() {};

  private final KeycloakAdminProperties properties;
  private final RestClient restClient;

  public KeycloakAdminAdapter(KeycloakAdminProperties properties) {
    this.properties = Objects.requireNonNull(properties, "properties");
    this.restClient = RestClient.create();
  }

  @Override
  public void revokeSessions(String subject) {
    restClient
        .post()
        .uri(userEndpoint(subject) + "/logout")
        .header(HttpHeaders.AUTHORIZATION, bearerToken())
        .retrieve()
        .toBodilessEntity();
  }

  @Override
  public void requireMfa(String subject) {
    String userUrl = userEndpoint(subject);
    String accessToken = bearerToken();
    Map<String, Object> user =
        restClient
            .get()
            .uri(userUrl)
            .header(HttpHeaders.AUTHORIZATION, accessToken)
            .retrieve()
            .body(JSON_OBJECT);
    if (user == null) {
      throw new IllegalStateException("Utilisateur Keycloak introuvable : " + subject);
    }
    List<String> requiredActions = requiredActionsOf(user);
    if (!requiredActions.contains(CONFIGURE_TOTP)) {
      requiredActions.add(CONFIGURE_TOTP);
      user.put("requiredActions", requiredActions);
    }
    restClient
        .put()
        .uri(userUrl)
        .header(HttpHeaders.AUTHORIZATION, accessToken)
        .contentType(MediaType.APPLICATION_JSON)
        .body(user)
        .retrieve()
        .toBodilessEntity();
  }

  private String bearerToken() {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "client_credentials");
    form.add("client_id", properties.clientId());
    form.add("client_secret", properties.clientSecret());
    Map<String, Object> response =
        restClient
            .post()
            .uri(tokenEndpoint())
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .body(form)
            .retrieve()
            .body(JSON_OBJECT);
    if (response == null || !(response.get("access_token") instanceof String token)) {
      throw new IllegalStateException("Jeton d'administration Keycloak absent de la réponse");
    }
    return "Bearer " + token;
  }

  private String tokenEndpoint() {
    return normalizedBaseUrl()
        + "/realms/"
        + encode(properties.realm())
        + "/protocol/openid-connect/token";
  }

  private String userEndpoint(String subject) {
    return normalizedBaseUrl()
        + "/admin/realms/"
        + encode(properties.realm())
        + "/users/"
        + encode(subject);
  }

  private String normalizedBaseUrl() {
    String url = properties.adminUrl();
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  private static String encode(String segment) {
    return UriUtils.encodePathSegment(segment, StandardCharsets.UTF_8);
  }

  private static List<String> requiredActionsOf(Map<String, Object> user) {
    List<String> actions = new ArrayList<>();
    if (user.get("requiredActions") instanceof Collection<?> values) {
      values.stream().filter(Objects::nonNull).map(String::valueOf).forEach(actions::add);
    }
    return actions;
  }
}
