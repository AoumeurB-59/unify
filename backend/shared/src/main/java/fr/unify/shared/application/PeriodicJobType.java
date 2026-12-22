package fr.unify.shared.application;

/**
 * Types des traitements périodiques portés par l'outbox et le worker au lot 1 (ADR 0019, ADR 0036).
 */
public enum PeriodicJobType {
  /** Purge de l'historique des connexions et des journaux techniques de plus de 6 mois. */
  PURGE_RETENTION,
  /** Vérification de l'intégrité de la chaîne de hachage du journal d'audit. */
  VERIFY_AUDIT_CHAIN
}
