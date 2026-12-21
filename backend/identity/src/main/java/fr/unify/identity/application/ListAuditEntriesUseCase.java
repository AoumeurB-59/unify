package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.shared.application.AuthorizationPort;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Cas d'usage de consultation du journal d'audit, réservé au Profil détenteur de la permission
 * {@code identity/audit/READ} (Administrateur au lot 1), avec filtres par période, type d'événement
 * et Personne (pseudonymisée pour la recherche).
 */
public final class ListAuditEntriesUseCase {

  public static final int MAX_PAGE_SIZE = 100;

  private final AuditLogRepository repository;
  private final AuthorizationPort authorization;
  private final PersonPseudonymizer pseudonymizer;

  public ListAuditEntriesUseCase(
      AuditLogRepository repository,
      AuthorizationPort authorization,
      PersonPseudonymizer pseudonymizer) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.pseudonymizer = Objects.requireNonNull(pseudonymizer, "pseudonymizer");
  }

  public AuditPageResult list(
      int page, int size, Instant from, Instant to, AuditEventType eventType, UUID personId) {
    authorization.require(IdentityPermissions.AUDIT_READ);
    List<AuditFieldError> errors = new ArrayList<>();
    if (page < 0) {
      errors.add(new AuditFieldError("page", AuditFieldError.OUT_OF_RANGE));
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      errors.add(new AuditFieldError("size", AuditFieldError.OUT_OF_RANGE));
    }
    if (from != null && to != null && from.isAfter(to)) {
      errors.add(new AuditFieldError("period", AuditFieldError.INVALID_PERIOD));
    }
    if (!errors.isEmpty()) {
      throw new AuditValidationException(errors);
    }
    String personPseudonym = personId == null ? null : pseudonymizer.pseudonymize(personId);
    return repository.search(new AuditLogQuery(page, size, from, to, eventType, personPseudonym));
  }
}
