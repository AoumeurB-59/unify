package fr.unify.identity.application;

import java.time.LocalDate;

/** Champs éditables d'une Personne transmis par le parcours self-service, avant validation. */
public record PersonProfileUpdate(
    String lastName, String firstName, LocalDate birthDate, String phone) {}
