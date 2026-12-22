package fr.unify.identity.application;

/** Bilan idempotent d'un chargement de données de démonstration (dev/test uniquement). */
public record DemoDataLoadResult(int created, int existing) {}
