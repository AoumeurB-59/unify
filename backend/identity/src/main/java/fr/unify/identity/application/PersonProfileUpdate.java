package fr.unify.identity.application;

/** Champs éditables d'une Personne transmis par le parcours self-service, avant validation. */
public record PersonProfileUpdate(String lastName, String firstName, String phone) {}
