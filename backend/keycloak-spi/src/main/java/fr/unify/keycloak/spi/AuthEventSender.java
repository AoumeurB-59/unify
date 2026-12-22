package fr.unify.keycloak.spi;

/** Port d'envoi d'un événement d'authentification vers le backend. */
@FunctionalInterface
interface AuthEventSender {

  void send(AuthEventPayload payload);
}
