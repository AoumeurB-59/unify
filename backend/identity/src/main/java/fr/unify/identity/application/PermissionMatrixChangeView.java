package fr.unify.identity.application;

import fr.unify.identity.domain.PermissionMatrixChange;
import java.util.Objects;

/**
 * Modification historisée de la matrice enrichie du nom de son auteur pour l'affichage. Le prénom
 * et le nom valent {@code null} lorsque le Compte utilisateur auteur n'existe plus.
 */
public record PermissionMatrixChangeView(
    PermissionMatrixChange change, String actorFirstName, String actorLastName) {

  public PermissionMatrixChangeView {
    Objects.requireNonNull(change, "change");
  }
}
