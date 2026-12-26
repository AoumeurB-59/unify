package fr.unify.identity.application;

/**
 * E-mail courant d'une Personne et marqueur d'anonymisation irréversible, vus par le contexte
 * identité.
 */
public record PersonEmailInfo(String email, boolean anonymized) {}
