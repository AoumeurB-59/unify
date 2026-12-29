package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;

/** Profil du catalogue accompagné du nombre de Comptes utilisateur qui le portent. */
public record ProfileView(Profile profile, long accountCount) {}
