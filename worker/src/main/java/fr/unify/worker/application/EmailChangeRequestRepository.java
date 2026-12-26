package fr.unify.worker.application;

import fr.unify.worker.domain.EmailChangeRequest;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Port sortant de persistance des demandes de changement d'e-mail côté worker (ADR 0040). */
public interface EmailChangeRequestRepository {

  Optional<EmailChangeRequest> findById(UUID id);

  /** Retourne l'adresse e-mail actuelle de la Personne (ancienne adresse à notifier). */
  Optional<String> findPersonEmail(UUID personId);

  /**
   * Enregistre l'empreinte SHA-256 du jeton sur une demande encore présente et non expirée ;
   * retourne {@code false} si la demande a été supprimée, remplacée ou est expirée.
   */
  boolean recordTokenHash(UUID id, String tokenHash, Instant now);

  /** Supprime les demandes expirées (expiration antérieure ou égale à {@code now}). */
  int deleteExpired(Instant now);
}
