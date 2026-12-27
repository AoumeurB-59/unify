package fr.unify.person.application;

import java.util.UUID;

/**
 * Port sortant de suppression de la demande de changement d'e-mail en attente d'une Personne lors
 * de son anonymisation irréversible ou d'une mise à jour directe de son e-mail (ADR 0027, ADR
 * 0040).
 */
@FunctionalInterface
public interface LinkedEmailChangeCleanupPort {

  /** Supprime la demande en attente de la Personne, invalidant son jeton éventuel. */
  void removePendingEmailChange(UUID personId);
}
