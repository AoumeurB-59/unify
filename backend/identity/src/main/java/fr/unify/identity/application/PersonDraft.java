package fr.unify.identity.application;

import java.time.LocalDate;

/**
 * Données d'identité civile transmises au contexte Personne pour créer ou retrouver une Personne.
 */
public record PersonDraft(
    String lastName, String firstName, LocalDate birthDate, String email, String phone) {}
