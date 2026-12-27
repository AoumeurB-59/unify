package fr.unify.person.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Port sortant vers le contexte identité pour la modification de l'e-mail d'une Personne par
 * l'administration (ADR 0040) : validation de l'adresse et de la langue, détection d'un Compte
 * utilisateur, demande différée, annulation et disponibilité de l'adresse.
 */
public interface PersonEmailAdministrationPort {

  /** Valide et normalise l'adresse et la langue, ou lève une erreur de validation. */
  ValidatedEmailChange validateEmailChange(String email, String language);

  /** Indique si la Personne possède un Compte utilisateur (actif, désactivé ou en invitation). */
  boolean hasLinkedAccount(UUID personId);

  /**
   * Crée ou remplace la demande de changement d'e-mail différée (canal `ADMINISTRATION`) ; renvoie
   * vide lorsque l'adresse cible est identique à l'adresse actuelle (no-op).
   */
  Optional<PendingEmailChangeView> requestDeferredEmailChange(
      UUID personId, ValidatedEmailChange validated, String actor);

  /** Annule la demande en attente de la Personne ; idempotent, audité si une demande existait. */
  void cancelPendingEmailChange(UUID personId, String actor);

  /**
   * Indique si l'adresse normalisée est ciblée par une autre demande en attente ou déjà détenue par
   * un utilisateur du fournisseur d'identité.
   */
  boolean isEmailTakenOutside(UUID personId, String email);
}
