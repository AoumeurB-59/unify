package fr.unify.shared.application;

import java.time.Instant;
import java.util.Optional;

/**
 * Port de révocation des sessions actives d'un sujet Keycloak : enregistre l'instant de révocation
 * afin qu'un jeton d'accès émis avant celui-ci soit refusé immédiatement (401), et permet de
 * consulter cet instant lors de la validation des jetons.
 */
@FunctionalInterface
public interface SessionRevocationPort {

  SessionRevocationPort NONE = subject -> {};

  /** Enregistre la révocation des sessions du sujet à l'instant courant. */
  void revoke(String subject);

  /** Retourne l'instant de la dernière révocation connue pour ce sujet, s'il existe. */
  default Optional<Instant> revokedAt(String subject) {
    return Optional.empty();
  }
}
