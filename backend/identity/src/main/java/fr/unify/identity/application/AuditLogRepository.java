package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEntry;
import java.util.List;
import java.util.Optional;

/** Port sortant de persistance du journal d'audit append-only (ADR 0030). */
public interface AuditLogRepository {

  /**
   * Sérialise les ajouts concurrents à la chaîne jusqu'à la fin de la transaction courante (verrou
   * consultatif PostgreSQL).
   */
  void lockForAppend();

  /** Retourne la dernière entrée de la chaîne (séquence la plus élevée), s'il en existe. */
  Optional<AuditEntry> findLast();

  /** Ajoute une entrée (séquence attribuée par la persistance) et retourne l'entrée complétée. */
  AuditEntry append(AuditEntry entry);

  /** Consulte le journal filtré, trié de la plus récente entrée à la plus ancienne. */
  AuditPageResult search(AuditLogQuery query);

  /**
   * Consulte l'historique des événements d'authentification d'une Personne pseudonymisée, trié de
   * la plus récente entrée à la plus ancienne (ADR 0034).
   */
  AuditPageResult searchAuthenticationEvents(String personPseudonym, int page, int size);

  /** Retourne toutes les entrées triées par séquence croissante pour vérifier la chaîne. */
  List<AuditEntry> findAllOrderedBySequence();
}
