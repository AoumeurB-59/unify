package fr.unify.identity.application;

/**
 * Données brutes de demande self-service de changement d'e-mail : adresse cible et langue
 * facultative (`fr` par défaut).
 */
public record RequestEmailChange(String email, String language) {}
