package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.PermissionMatrixChange;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import fr.unify.shared.domain.PermissionAction;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'attribution et de retrait d'une permission à un Profil dans la matrice (ADR 0021,
 * ADR 0043), réservé aux détenteurs de la permission {@code identity/permission-matrix/UPDATE}.
 * Tout code de Profil existant est accepté ; un code inconnu renvoie {@code 404 PROFILE_NOT_FOUND}.
 * Toute permission manipulée doit appartenir au catalogue déclaré ; une permission nécessaire au
 * fonctionnement du module {@code identity} ne peut pas être retirée. Chaque modification est
 * historisée (avant/après, auteur, date) et tracée dans le journal d'audit dans la même
 * transaction.
 */
public class UpdatePermissionMatrixUseCase {

  private final PermissionMatrixRepository matrix;
  private final PermissionMatrixChangeRepository changes;
  private final ProfileRepository profiles;
  private final PermissionCatalogPort catalog;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PersonPseudonymizer pseudonymizer;
  private final AuditLogRecorder auditLog;
  private final Clock clock;

  public UpdatePermissionMatrixUseCase(
      PermissionMatrixRepository matrix,
      PermissionMatrixChangeRepository changes,
      ProfileRepository profiles,
      PermissionCatalogPort catalog,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonPseudonymizer pseudonymizer,
      AuditLogRecorder auditLog,
      Clock clock) {
    this.matrix = Objects.requireNonNull(matrix, "matrix");
    this.changes = Objects.requireNonNull(changes, "changes");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.catalog = Objects.requireNonNull(catalog, "catalog");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.pseudonymizer = Objects.requireNonNull(pseudonymizer, "pseudonymizer");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Transactional
  public ProfilePermissionsView grant(
      String profile, String module, String feature, PermissionAction action) {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_UPDATE);
    Objects.requireNonNull(profile, "profile");
    requireExistingProfile(profile);
    Permission permission = requireCatalogPermission(module, feature, action);
    Set<Permission> current = currentPermissions(profile);
    if (current.contains(permission)) {
      throw new PermissionAlreadyGrantedException(profile, permission);
    }
    return applyChange(profile, permission, current, true);
  }

  @Transactional
  public ProfilePermissionsView revoke(
      String profile, String module, String feature, PermissionAction action) {
    authorization.require(IdentityPermissions.PERMISSION_MATRIX_UPDATE);
    Objects.requireNonNull(profile, "profile");
    requireExistingProfile(profile);
    Permission permission = requireCatalogPermission(module, feature, action);
    if (IdentityPermissions.isProtected(permission)) {
      throw new ProtectedPermissionException(profile, permission);
    }
    Set<Permission> current = currentPermissions(profile);
    if (!current.contains(permission)) {
      throw new PermissionNotGrantedException(profile, permission);
    }
    return applyChange(profile, permission, current, false);
  }

  private void requireExistingProfile(String profile) {
    profiles.findByCode(profile).orElseThrow(() -> new ProfileNotFoundException(profile));
  }

  private Permission requireCatalogPermission(
      String module, String feature, PermissionAction action) {
    return catalog
        .find(module, feature, action)
        .orElseThrow(() -> new UnknownPermissionException(module, feature, action));
  }

  private Set<Permission> currentPermissions(String profile) {
    Map<String, Set<Permission>> byProfile = matrix.findPermissionsByProfile(Set.of(profile));
    return byProfile.getOrDefault(profile, Set.of());
  }

  private ProfilePermissionsView applyChange(
      String profile, Permission permission, Set<Permission> current, boolean granting) {
    boolean grantedBefore = !granting;
    boolean grantedAfter = granting;
    Actor actor = resolveActor();
    if (granting) {
      matrix.add(profile, permission);
    } else {
      matrix.remove(profile, permission);
    }
    Instant occurredAt = clock.instant().truncatedTo(ChronoUnit.MICROS);
    PermissionMatrixChange change =
        PermissionMatrixChange.create(
            UUID.randomUUID(),
            occurredAt,
            actor.subject(),
            actor.personPseudonym(),
            profile,
            permission,
            grantedBefore,
            grantedAfter);
    changes.append(change);
    auditLog.record(
        new AuditEvent(
            actor.subject(),
            AuditEventType.PERMISSION_MATRIX_UPDATED,
            actor.personId(),
            Map.of(
                "profile", profile,
                "permission", permission.label(),
                "change", granting ? "GRANTED" : "REVOKED",
                "before", Boolean.toString(grantedBefore),
                "after", Boolean.toString(grantedAfter))));
    Set<Permission> updated = new HashSet<>(current);
    if (granting) {
      updated.add(permission);
    } else {
      updated.remove(permission);
    }
    List<Permission> sorted = PermissionOrdering.sorted(updated);
    return new ProfilePermissionsView(profile, sorted, sorted);
  }

  private Actor resolveActor() {
    String subject =
        currentSubject
            .currentSubject()
            .orElseThrow(
                () -> new IllegalStateException("Aucun sujet authentifié après autorisation"));
    UserAccount account =
        accounts
            .findBySubject(subject)
            .orElseThrow(() ->
                new IllegalStateException(
                    "Compte utilisateur introuvable pour le sujet " + subject));
    return new Actor(subject, account.personId(), pseudonymizer.pseudonymize(account.personId()));
  }

  private record Actor(String subject, UUID personId, String personPseudonym) {}
}
