package fr.unify.identity.application;

import fr.unify.identity.domain.PermissionMatrixChange;
import java.util.List;

/** Port sortant de persistance de l'historique des modifications de la matrice (ADR 0021). */
public interface PermissionMatrixChangeRepository {

  /**
   * Ajoute une modification (séquence attribuée par la persistance) et retourne l'entrée complétée.
   */
  PermissionMatrixChange append(PermissionMatrixChange change);

  /** Consulte l'historique, trié de la modification la plus récente à la plus ancienne. */
  PermissionMatrixChangePage search(int page, int size);

  /** Retourne toutes les modifications triées par séquence croissante. */
  List<PermissionMatrixChange> findAllOrderedBySequence();
}
