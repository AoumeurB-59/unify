package fr.unify.identity.application;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Identité civile et e-mail d'une Personne, vus par le contexte identité (sans le coupler à
 * Person).
 */
public record PersonSummary(
    UUID id, String lastName, String firstName, LocalDate birthDate, String email) {}
