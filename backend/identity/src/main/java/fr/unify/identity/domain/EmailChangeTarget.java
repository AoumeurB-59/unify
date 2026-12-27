package fr.unify.identity.domain;

/** Cible validée et normalisée d'un changement d'e-mail : adresse et langue des e-mails. */
public record EmailChangeTarget(String email, EmailChangeLanguage language) {}
