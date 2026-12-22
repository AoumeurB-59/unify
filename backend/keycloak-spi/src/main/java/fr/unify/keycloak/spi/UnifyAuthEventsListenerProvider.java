package fr.unify.keycloak.spi;

import java.util.Objects;
import java.util.concurrent.Executor;
import org.keycloak.events.Event;
import org.keycloak.events.EventListenerProvider;
import org.keycloak.events.admin.AdminEvent;

/**
 * Listener SPI Keycloak (ADR 0034) : transmet de façon asynchrone les événements d'authentification
 * retenus à l'endpoint interne du backend, sans bloquer ni faire échouer le flux d'authentification
 * Keycloak.
 */
final class UnifyAuthEventsListenerProvider implements EventListenerProvider {

  private static final System.Logger LOGGER =
      System.getLogger(UnifyAuthEventsListenerProvider.class.getName());

  private final AuthEventSender sender;
  private final Executor executor;

  UnifyAuthEventsListenerProvider(AuthEventSender sender, Executor executor) {
    this.sender = sender;
    this.executor = Objects.requireNonNull(executor, "executor");
  }

  @Override
  public void onEvent(Event event) {
    if (sender == null) {
      return;
    }
    AuthEventMapper.from(event)
        .ifPresent(payload -> {
          try {
            executor.execute(() -> {
              try {
                sender.send(payload);
              } catch (RuntimeException exception) {
                LOGGER.log(
                    System.Logger.Level.WARNING,
                    "Échec de l'envoi de l'événement d'authentification : "
                        + exception.getMessage());
              }
            });
          } catch (RuntimeException exception) {
            LOGGER.log(
                System.Logger.Level.WARNING,
                "Événement d'authentification ignoré (file saturée) : " + exception.getMessage());
          }
        });
  }

  @Override
  public void onEvent(AdminEvent event, boolean includeRepresentation) {
    // Les événements d'administration Keycloak ne font pas partie du flux d'audit
    // d'authentification.
  }

  @Override
  public void close() {}
}
