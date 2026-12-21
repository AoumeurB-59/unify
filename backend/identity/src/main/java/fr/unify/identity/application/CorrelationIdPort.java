package fr.unify.identity.application;

/** Port fournissant l'identifiant de corrélation (trace) de l'exécution courante. */
@FunctionalInterface
public interface CorrelationIdPort {

  String currentCorrelationId();
}
