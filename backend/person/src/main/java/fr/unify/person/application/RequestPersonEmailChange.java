package fr.unify.person.application;

/** Données brutes de la demande de changement d'e-mail par l'administration. */
public record RequestPersonEmailChange(String email, String language) {}
