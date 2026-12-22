package fr.unify.keycloak.spi;

import java.net.URI;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.keycloak.Config;
import org.keycloak.events.EventListenerProvider;
import org.keycloak.events.EventListenerProviderFactory;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;

/**
 * Fabrique du listener SPI Keycloak « unify-auth-events » (ADR 0034). L'endpoint interne et le
 * secret de service proviennent de la configuration externe (variables d'environnement en premier,
 * avec repli sur les propriétés système ou le scope Keycloak pour les tests et l'exploitation) ;
 * sans configuration complète, le listener reste inactif et les événements Keycloak restent la
 * source de secours.
 */
public class UnifyAuthEventsListenerProviderFactory implements EventListenerProviderFactory {

  public static final String ID = "unify-auth-events";
  static final String ENDPOINT_ENVIRONMENT = "UNIFY_AUTH_EVENTS_ENDPOINT";
  static final String SECRET_ENVIRONMENT = "UNIFY_AUTH_EVENTS_SECRET";
  private static final int QUEUE_CAPACITY = 1000;

  private static final System.Logger LOGGER =
      System.getLogger(UnifyAuthEventsListenerProviderFactory.class.getName());

  private AuthEventSender sender;
  private ExecutorService executor;

  @Override
  public EventListenerProvider create(KeycloakSession session) {
    return new UnifyAuthEventsListenerProvider(sender, executor());
  }

  private synchronized ExecutorService executor() {
    if (executor == null) {
      // File bornée : en cas d'indisponibilité prolongée du backend, les événements sont rejetés
      // sans accumuler indéfiniment en mémoire ; Keycloak reste la source de secours.
      executor =
          new ThreadPoolExecutor(
              1,
              1,
              0L,
              TimeUnit.MILLISECONDS,
              new ArrayBlockingQueue<>(QUEUE_CAPACITY),
              runnable -> {
                Thread thread = new Thread(runnable, "unify-auth-events");
                thread.setDaemon(true);
                return thread;
              },
              new ThreadPoolExecutor.AbortPolicy());
    }
    return executor;
  }

  @Override
  public void init(Config.Scope config) {
    String endpoint = setting(ENDPOINT_ENVIRONMENT, config);
    String secret = setting(SECRET_ENVIRONMENT, config);
    if (endpoint == null || secret == null) {
      LOGGER.log(
          System.Logger.Level.WARNING,
          "Listener unify-auth-events inactif : "
              + ENDPOINT_ENVIRONMENT
              + " et "
              + SECRET_ENVIRONMENT
              + " sont requis");
      sender = null;
      return;
    }
    sender = new HttpAuthEventSender(URI.create(endpoint), secret);
  }

  private static String setting(String name, Config.Scope config) {
    String value = System.getProperty(name);
    if (value == null || value.isBlank()) {
      value = System.getenv(name);
    }
    if ((value == null || value.isBlank()) && config != null) {
      value = config.get(name);
    }
    return value == null || value.isBlank() ? null : value;
  }

  @Override
  public void postInit(KeycloakSessionFactory factory) {
    // Aucune dépendance à un autre fournisseur Keycloak.
  }

  @Override
  public void close() {
    if (executor != null) {
      executor.shutdown();
    }
  }

  @Override
  public String getId() {
    return ID;
  }
}
