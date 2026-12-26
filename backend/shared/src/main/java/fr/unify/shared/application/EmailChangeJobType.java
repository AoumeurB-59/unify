package fr.unify.shared.application;

/**
 * Types des jobs publiés par l'outbox pour le changement d'e-mail vérifié par l'application (ADR
 * 0040). La charge utile d'un job ne porte que l'identifiant de la demande en attente.
 */
public enum EmailChangeJobType {
  /** Génération du jeton et envoi de l'e-mail de vérification à la nouvelle adresse. */
  EMAIL_CHANGE_VERIFICATION,
  /** Envoi de la notification informative à l'ancienne adresse, sans lien ni jeton. */
  EMAIL_CHANGE_NOTIFICATION
}
