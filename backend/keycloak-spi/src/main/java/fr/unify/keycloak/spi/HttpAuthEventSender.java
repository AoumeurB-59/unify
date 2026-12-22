package fr.unify.keycloak.spi;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

/**
 * Envoie un événement d'authentification en JSON à l'endpoint interne du backend, authentifié par
 * le secret de service partagé (en-tête {@code X-Unify-Service-Secret}, hors code source). Un échec
 * est journalisé sans jamais interrompre Keycloak : les événements restent enregistrés côté
 * Keycloak en secours.
 */
final class HttpAuthEventSender implements AuthEventSender {

  static final String SECRET_HEADER = "X-Unify-Service-Secret";
  private static final System.Logger LOGGER = System.getLogger(HttpAuthEventSender.class.getName());
  private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(5);

  private final URI endpoint;
  private final String secret;
  private final HttpClient client;

  HttpAuthEventSender(URI endpoint, String secret) {
    this.endpoint = Objects.requireNonNull(endpoint, "endpoint");
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException("Le secret du canal interne est requis");
    }
    this.secret = secret;
    this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
  }

  @Override
  public void send(AuthEventPayload payload) {
    HttpRequest request =
        HttpRequest.newBuilder(endpoint)
            .timeout(REQUEST_TIMEOUT)
            .header("Content-Type", "application/json")
            .header(SECRET_HEADER, secret)
            .POST(HttpRequest.BodyPublishers.ofString(payload.toJson(), StandardCharsets.UTF_8))
            .build();
    try {
      HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        LOGGER.log(
            System.Logger.Level.WARNING,
            "L'endpoint des événements d'authentification a répondu " + response.statusCode());
      }
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      LOGGER.log(System.Logger.Level.WARNING, "Envoi de l'événement d'authentification interrompu");
    } catch (Exception exception) {
      LOGGER.log(
          System.Logger.Level.WARNING,
          "Échec de l'envoi de l'événement d'authentification : " + exception);
    }
  }
}
