package fr.unify.identity.application;

import java.time.LocalDate;

/**
 * Données du premier Administrateur à amorcer : identité civile et coordonnées de la Personne qui
 * sera rattachée à son Compte utilisateur (ADR 0032).
 */
public record BootstrapAdministratorCommand(
    String lastName, String firstName, LocalDate birthDate, String email, String phone) {}
