package fr.unify.identity.infrastructure.keycloak;

import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriUtils;

/** Adaptateur de l'API Admin Keycloak (ADR 0034). */
public class KeycloakAdminAdapter implements IdentityProviderPort {

  private static final String CONFIGURE_TOTP = "CONFIGURE_TOTP";
  private static final String UPDATE_PASSWORD = "UPDATE_PASSWORD";
  private static final String VERIFY_EMAIL = "VERIFY_EMAIL";
  private static final List<String> ACTIVATION_ACTIONS = List.of(UPDATE_PASSWORD, VERIFY_EMAIL);
  private static final String OTP_CREDENTIAL_TYPE = "otp";
  private static final ParameterizedTypeReference<Map<String, Object>> JSON_OBJECT =
      new ParameterizedTypeReference<>() {};
  private static final ParameterizedTypeReference<List<Map<String, Object>>> JSON_LIST =
      new ParameterizedTypeReference<>() {};

  private final KeycloakAdminProperties properties;
  private final RestClient restClient;

  public KeycloakAdminAdapter(KeycloakAdminProperties properties) {
    this.properties = Objects.requireNonNull(properties, "properties");
    this.restClient = RestClient.create();
  }

  @Override
  public void revokeSessions(String subject) {
    adminCall(
        "révocation des sessions",
        () -> {
          restClient
              .post()
              .uri(userEndpoint(subject) + "/logout")
              .header(HttpHeaders.AUTHORIZATION, authorizationHeader())
              .retrieve()
              .toBodilessEntity();
          return null;
        });
  }

  @Override
  public void disableUser(String subject) {
    setEnabled(subject, false, "désactivation de l'utilisateur");
    revokeSessions(subject);
  }

  @Override
  public void enableUser(String subject) {
    setEnabled(subject, true, "réactivation de l'utilisateur");
  }

  @Override
  public void deleteUser(String subject) {
    Objects.requireNonNull(subject, "subject");
    adminCall(
        "suppression de l'utilisateur",
        () -> {
          try {
            restClient
                .delete()
                .uri(userEndpoint(subject))
                .header(HttpHeaders.AUTHORIZATION, authorizationHeader())
                .retrieve()
                .toBodilessEntity();
          } catch (RestClientResponseException exception) {
            // Un utilisateur déjà absent de Keycloak est considéré comme supprimé.
            if (exception.getStatusCode().value() != 404) {
              throw exception;
            }
          }
          return null;
        });
  }

  @Override
  public void anonymizeUser(String subject, IdentityProviderUser anonymousIdentity) {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(anonymousIdentity, "anonymousIdentity");
    adminCall(
        "anonymisation de l'utilisateur",
        () -> {
          try {
            String authorization = authorizationHeader();
            String userUrl = userEndpoint(subject);
            Map<String, Object> user = fetchUserOrNull(userUrl, authorization);
            if (user == null) {
              return null;
            }
            user.put("username", anonymousIdentity.email());
            user.put("email", anonymousIdentity.email());
            user.put("firstName", anonymousIdentity.firstName());
            user.put("lastName", anonymousIdentity.lastName());
            updateUser(userUrl, authorization, user);
          } catch (RestClientResponseException exception) {
            // Un utilisateur déjà absent de Keycloak n'a plus de données personnelles à effacer.
            if (exception.getStatusCode().value() != 404) {
              throw exception;
            }
          }
          return null;
        });
  }

  @Override
  public void requireMfa(String subject) {
    adminCall(
        "exigence du MFA",
        () -> {
          requireMfaOf(subject);
          return null;
        });
  }

  private void setEnabled(String subject, boolean enabled, String operation) {
    adminCall(
        operation,
        () -> {
          String authorization = authorizationHeader();
          String userUrl = userEndpoint(subject);
          Map<String, Object> user = fetchUser(userUrl, authorization, subject);
          user.put("enabled", enabled);
          updateUser(userUrl, authorization, user);
          return null;
        });
  }

  private void requireMfaOf(String subject) {
    String authorization = authorizationHeader();
    String userUrl = userEndpoint(subject);
    if (hasOtpCredential(userUrl + "/credentials", authorization)) {
      return;
    }
    Map<String, Object> user = fetchUser(userUrl, authorization, subject);
    List<String> requiredActions = requiredActionsOf(user);
    if (requiredActions.contains(CONFIGURE_TOTP)) {
      return;
    }
    requiredActions.add(CONFIGURE_TOTP);
    user.put("requiredActions", requiredActions);
    updateUser(userUrl, authorization, user);
  }

  private Map<String, Object> fetchUser(String userUrl, String authorization, String subject) {
    Map<String, Object> user = fetchUserOrNull(userUrl, authorization);
    if (user == null) {
      throw new IdentityProviderException("Utilisateur Keycloak introuvable : " + subject);
    }
    return user;
  }

  private Map<String, Object> fetchUserOrNull(String userUrl, String authorization) {
    return restClient
        .get()
        .uri(userUrl)
        .header(HttpHeaders.AUTHORIZATION, authorization)
        .retrieve()
        .body(JSON_OBJECT);
  }

  private void updateUser(String userUrl, String authorization, Map<String, Object> user) {
    restClient
        .put()
        .uri(userUrl)
        .header(HttpHeaders.AUTHORIZATION, authorization)
        .contentType(MediaType.APPLICATION_JSON)
        .body(user)
        .retrieve()
        .toBodilessEntity();
  }

  @Override
  public Optional<String> findUserByEmail(String email) {
    Objects.requireNonNull(email, "email");
    return adminCall(
        "recherche de l'utilisateur",
        () -> {
          List<Map<String, Object>> users =
              restClient
                  .get()
                  .uri(usersEndpoint() + "?email={email}&exact=true", email)
                  .header(HttpHeaders.AUTHORIZATION, authorizationHeader())
                  .retrieve()
                  .body(JSON_LIST);
          if (users == null) {
            return Optional.<String>empty();
          }
          return users.stream()
              .map(user -> user.get("id"))
              .filter(String.class::isInstance)
              .map(String.class::cast)
              .filter(id -> !id.isBlank())
              .findFirst();
        });
  }

  @Override
  public String createUser(IdentityProviderUser user) {
    Objects.requireNonNull(user, "user");
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("username", user.email());
    payload.put("email", user.email());
    payload.put("firstName", user.firstName());
    payload.put("lastName", user.lastName());
    payload.put("enabled", true);
    payload.put("emailVerified", false);
    payload.put("requiredActions", ACTIVATION_ACTIONS);
    ResponseEntity<Void> response =
        adminCall(
            "création de l'utilisateur",
            () ->
                restClient
                    .post()
                    .uri(usersEndpoint())
                    .header(HttpHeaders.AUTHORIZATION, authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity());
    return subjectFromLocation(response.getHeaders().getFirst(HttpHeaders.LOCATION))
        .or(() -> findUserByEmail(user.email()))
        .orElseThrow(() ->
            new IdentityProviderException(
                "Utilisateur Keycloak créé introuvable après création : " + user.email()));
  }

  @Override
  public void sendActivationEmail(String subject) {
    adminCall(
        "envoi de l'e-mail d'activation",
        () -> {
          restClient
              .put()
              .uri(userEndpoint(subject) + "/execute-actions-email")
              .header(HttpHeaders.AUTHORIZATION, authorizationHeader())
              .contentType(MediaType.APPLICATION_JSON)
              .body(ACTIVATION_ACTIONS)
              .retrieve()
              .toBodilessEntity();
          return null;
        });
  }

  @Override
  public void updateLoginEmail(String subject, String email) {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(email, "email");
    adminCall(
        "mise à jour de l'identité de connexion",
        () -> {
          String authorization = authorizationHeader();
          String userUrl = userEndpoint(subject);
          Map<String, Object> user = fetchUser(userUrl, authorization, subject);
          user.put("username", email);
          user.put("email", email);
          user.put("emailVerified", true);
          updateUser(userUrl, authorization, user);
          return null;
        });
  }

  private static <T> T adminCall(String operation, Supplier<T> call) {
    try {
      return call.get();
    } catch (RestClientResponseException exception) {
      throw new IdentityProviderException(
          "API Admin Keycloak indisponible : "
              + operation
              + " a échoué (HTTP "
              + exception.getStatusCode().value()
              + ")",
          exception);
    } catch (RestClientException exception) {
      throw new IdentityProviderException(
          "API Admin Keycloak indisponible : " + operation + " a échoué", exception);
    }
  }

  private boolean hasOtpCredential(String credentialsUrl, String authorization) {
    List<Map<String, Object>> credentials =
        restClient
            .get()
            .uri(credentialsUrl)
            .header(HttpHeaders.AUTHORIZATION, authorization)
            .retrieve()
            .body(JSON_LIST);
    return credentials != null
        && credentials.stream()
            .anyMatch(credential -> OTP_CREDENTIAL_TYPE.equals(credential.get("type")));
  }

  private String authorizationHeader() {
    if (isBlank(properties.adminUrl())
        || isBlank(properties.realm())
        || isBlank(properties.clientId())
        || isBlank(properties.clientSecret())) {
      throw new IdentityProviderException(
          "Identifiants du client de service Keycloak absents"
              + " (KEYCLOAK_ADMIN_URL, KEYCLOAK_REALM, KEYCLOAK_ADMIN_CLIENT_ID,"
              + " KEYCLOAK_ADMIN_CLIENT_SECRET requis)");
    }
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
      throw new IdentityProviderException("Jeton d'administration Keycloak absent de la réponse");
    }
    return "Bearer " + token;
  }

  private String tokenEndpoint() {
    return normalizedBaseUrl()
        + "/realms/"
        + encode(properties.realm())
        + "/protocol/openid-connect/token";
  }

  private String usersEndpoint() {
    return normalizedBaseUrl() + "/admin/realms/" + encode(properties.realm()) + "/users";
  }

  private String userEndpoint(String subject) {
    return usersEndpoint() + "/" + encode(subject);
  }

  private String normalizedBaseUrl() {
    String url = properties.adminUrl();
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }

  private static String encode(String segment) {
    return UriUtils.encodePathSegment(segment, StandardCharsets.UTF_8);
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  private static Optional<String> subjectFromLocation(String location) {
    if (location == null || location.isBlank()) {
      return Optional.empty();
    }
    try {
      String path = URI.create(location).getPath();
      if (path == null || path.isBlank()) {
        return Optional.empty();
      }
      String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
      int separator = trimmed.lastIndexOf('/');
      String segment = separator >= 0 ? trimmed.substring(separator + 1) : trimmed;
      if (segment.isBlank()) {
        return Optional.empty();
      }
      return Optional.of(UriUtils.decode(segment, StandardCharsets.UTF_8));
    } catch (IllegalArgumentException exception) {
      return Optional.empty();
    }
  }

  private static List<String> requiredActionsOf(Map<String, Object> user) {
    List<String> actions = new ArrayList<>();
    if (user.get("requiredActions") instanceof Collection<?> values) {
      values.stream().filter(Objects::nonNull).map(String::valueOf).forEach(actions::add);
    }
    return actions;
  }
}
