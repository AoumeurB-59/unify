package fr.unify.shared.application;

import fr.unify.shared.domain.Permission;

/**
 * Port entrant d'autorisation : vérifie qu'un cas d'usage peut s'exécuter pour l'utilisateur
 * authentifié courant, en échouant par {@link AccessDeniedException} (403) sinon.
 */
@FunctionalInterface
public interface AuthorizationPort {

  /**
   * Exige la permission donnée pour l'utilisateur authentifié courant.
   *
   * @throws AccessDeniedException si l'utilisateur n'est pas authentifié, n'a pas de compte actif
   *     ou ne détient pas la permission
   */
  void require(Permission permission);
}
