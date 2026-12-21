package fr.unify.identity.application;

/**
 * Port sortant de provisionnement d'une Personne rattachée à un Compte utilisateur créé par une
 * commande d'amorçage : retrouve la Personne par e-mail normalisé ou la crée après validation.
 */
public interface PersonProvisioningPort {

  PersonSummary findOrCreate(PersonDraft draft);
}
