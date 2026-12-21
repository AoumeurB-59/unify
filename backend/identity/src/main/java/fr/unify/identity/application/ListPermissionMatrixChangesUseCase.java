package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Cas d'usage de consultation de l'historique des modifications de la matrice Profil → permissions
 * (ADR 0021), réservé aux détenteurs de la permission {@code identity/permission-matrix/READ}.
 */
public final class ListPermissionMatrixChangesUseCase {

  public static final int MAX_PAGE_SIZE = 100;

  private final PermissionMatrixChangeRepository repository;
  private final AuthorizationPort authorization;

  public ListPermissionMatrixChangesUseCase(
      PermissionMatrixChangeRepository repository, AuthorizationPort authorization) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public PermissionMatrixChangePage list(int page, int size) {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_READ);
    List<PermissionMatrixFieldError> errors = new ArrayList<>();
    if (page < 0) {
      errors.add(new PermissionMatrixFieldError("page", PermissionMatrixFieldError.OUT_OF_RANGE));
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      errors.add(new PermissionMatrixFieldError("size", PermissionMatrixFieldError.OUT_OF_RANGE));
    }
    if (!errors.isEmpty()) {
      throw new PermissionMatrixValidationException(errors);
    }
    return repository.search(page, size);
  }
}
