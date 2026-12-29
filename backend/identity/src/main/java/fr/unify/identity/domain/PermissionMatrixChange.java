package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Modification historisée de la matrice Profil → permissions (ADR 0021) : attribution ou retrait
 * d'une permission à un Profil, avec l'état avant/après, l'auteur et la date. Le Profil est
 * référencé par son code, sans clé étrangère afin que l'historique survive à sa suppression.
 */
public record PermissionMatrixChange(
    UUID id,
    long sequence,
    Instant occurredAt,
    String actor,
    String personPseudonym,
    String profile,
    Permission permission,
    boolean grantedBefore,
    boolean grantedAfter) {

  public PermissionMatrixChange {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(occurredAt, "occurredAt");
    requireNonBlank(actor, "actor");
    requireNonBlank(personPseudonym, "personPseudonym");
    requireNonBlank(profile, "profile");
    Objects.requireNonNull(permission, "permission");
    if (grantedBefore == grantedAfter) {
      throw new IllegalArgumentException(
          "Une modification de la matrice doit changer l'état de la permission");
    }
  }

  /** Crée une modification à persister (la séquence est attribuée par la persistance). */
  public static PermissionMatrixChange create(
      UUID id,
      Instant occurredAt,
      String actor,
      String personPseudonym,
      String profile,
      Permission permission,
      boolean grantedBefore,
      boolean grantedAfter) {
    return new PermissionMatrixChange(
        id,
        0L,
        occurredAt,
        actor,
        personPseudonym,
        profile,
        permission,
        grantedBefore,
        grantedAfter);
  }

  /** Reconstitue une modification lue depuis la persistance (séquence déjà attribuée). */
  public static PermissionMatrixChange reconstitute(
      UUID id,
      long sequence,
      Instant occurredAt,
      String actor,
      String personPseudonym,
      String profile,
      Permission permission,
      boolean grantedBefore,
      boolean grantedAfter) {
    return new PermissionMatrixChange(
        id,
        sequence,
        occurredAt,
        actor,
        personPseudonym,
        profile,
        permission,
        grantedBefore,
        grantedAfter);
  }

  /** Retourne la même modification avec la séquence attribuée par la persistance. */
  public PermissionMatrixChange withSequence(long assignedSequence) {
    return new PermissionMatrixChange(
        id,
        assignedSequence,
        occurredAt,
        actor,
        personPseudonym,
        profile,
        permission,
        grantedBefore,
        grantedAfter);
  }

  private static void requireNonBlank(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException("Le champ " + name + " ne peut pas être vide");
    }
  }
}
