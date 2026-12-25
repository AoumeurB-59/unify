package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.shared.application.AuthorizationPort;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Cas d'usage de consultation de l'historique des modifications de la matrice Profil → permissions
 * (ADR 0021), réservé aux détenteurs de la permission {@code identity/permission-matrix/READ}. Le
 * nom de l'auteur est résolu à la lecture depuis son Compte utilisateur et sa Personne, afin de
 * respecter l'anonymisation RGPD et de rester vide si le Compte a été supprimé.
 */
public final class ListPermissionMatrixChangesUseCase {

  public static final int MAX_PAGE_SIZE = 100;

  private final PermissionMatrixChangeRepository repository;
  private final AuthorizationPort authorization;
  private final UserAccountRepository accounts;
  private final PersonDirectoryPort personDirectory;

  public ListPermissionMatrixChangesUseCase(
      PermissionMatrixChangeRepository repository,
      AuthorizationPort authorization,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personDirectory = Objects.requireNonNull(personDirectory, "personDirectory");
  }

  public PermissionMatrixChangeViewPage list(int page, int size) {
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
    PermissionMatrixChangePage result = repository.search(page, size);
    Map<String, Optional<PersonSummary>> actors = new HashMap<>();
    List<PermissionMatrixChangeView> items =
        result.items().stream()
            .map(change -> viewOf(change, actors.computeIfAbsent(change.actor(), this::findActor)))
            .toList();
    return new PermissionMatrixChangeViewPage(
        items, result.page(), result.size(), result.totalElements(), result.totalPages());
  }

  private Optional<PersonSummary> findActor(String subject) {
    return accounts
        .findBySubject(subject)
        .flatMap(account -> personDirectory.findById(account.personId()));
  }

  private static PermissionMatrixChangeView viewOf(
      PermissionMatrixChange change, Optional<PersonSummary> actor) {
    return actor
        .map(
            person -> new PermissionMatrixChangeView(change, person.firstName(), person.lastName()))
        .orElseGet(() -> new PermissionMatrixChangeView(change, null, null));
  }
}
