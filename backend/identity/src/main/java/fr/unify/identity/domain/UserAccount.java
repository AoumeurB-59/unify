package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Compte utilisateur (ADR 0021, ADR 0022) : rattaché à une Personne par son identifiant et lié au
 * sujet Keycloak {@code sub}. Il porte ses Profils cumulables ; le Profil « Élève / Adhérent »
 * (self-service) est toujours attribué.
 */
public final class UserAccount {

  public static final int MAX_SUBJECT_LENGTH = 255;

  private final UUID id;
  private final UUID personId;
  private final String subject;
  private final AccountStatus status;
  private final InvitationStatus invitationStatus;
  private final Instant createdAt;
  private final Set<Profile> profiles;

  private UserAccount(
      UUID id,
      UUID personId,
      String subject,
      AccountStatus status,
      InvitationStatus invitationStatus,
      Instant createdAt,
      Set<Profile> profiles) {
    this.id = Objects.requireNonNull(id, "id");
    this.personId = Objects.requireNonNull(personId, "personId");
    this.subject = subject;
    this.status = Objects.requireNonNull(status, "status");
    this.invitationStatus = Objects.requireNonNull(invitationStatus, "invitationStatus");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.profiles = profiles;
  }

  /**
   * Crée un Compte utilisateur actif, dont l'invitation est en attente, et attribue automatiquement
   * le Profil self-service « Élève / Adhérent ».
   */
  public static UserAccount create(UUID personId, String subject, Collection<Profile> profiles) {
    Objects.requireNonNull(personId, "personId");
    String normalizedSubject = normalizeSubject(subject);
    return new UserAccount(
        UUID.randomUUID(),
        personId,
        normalizedSubject,
        AccountStatus.ACTIVE,
        InvitationStatus.PENDING,
        Instant.now(),
        normalizeProfiles(profiles));
  }

  /** Reconstitue un Compte utilisateur lu depuis la persistance (données déjà validées). */
  public static UserAccount reconstitute(
      UUID id,
      UUID personId,
      String subject,
      AccountStatus status,
      InvitationStatus invitationStatus,
      Instant createdAt,
      Collection<Profile> profiles) {
    return new UserAccount(
        id,
        personId,
        normalizeSubject(subject),
        status,
        invitationStatus,
        createdAt,
        normalizeProfiles(profiles));
  }

  public UUID id() {
    return id;
  }

  public UUID personId() {
    return personId;
  }

  public String subject() {
    return subject;
  }

  public AccountStatus status() {
    return status;
  }

  public InvitationStatus invitationStatus() {
    return invitationStatus;
  }

  public Instant createdAt() {
    return createdAt;
  }

  /** Profils du compte, triés dans l'ordre de déclaration et incluant toujours le self-service. */
  public Set<Profile> profiles() {
    return profiles;
  }

  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  public boolean hasProfile(Profile profile) {
    return profiles.contains(Objects.requireNonNull(profile, "profile"));
  }

  public boolean isInvitationPending() {
    return invitationStatus == InvitationStatus.PENDING;
  }

  /**
   * Marque l'invitation comme acceptée par l'invité sans modifier l'identité ni les Profils du
   * compte. L'acceptation d'une invitation déjà acceptée est idempotente.
   */
  public UserAccount acceptInvitation() {
    if (invitationStatus == InvitationStatus.ACCEPTED) {
      return this;
    }
    return new UserAccount(
        id, personId, subject, status, InvitationStatus.ACCEPTED, createdAt, profiles);
  }

  /** Droits effectifs du compte : union des permissions de ses Profils dans la matrice donnée. */
  public Set<Permission> effectivePermissions(Map<Profile, Set<Permission>> permissionsByProfile) {
    return EffectivePermissions.union(profiles, permissionsByProfile);
  }

  /**
   * Attribue un Profil supplémentaire au compte sans modifier son identité, son état, son
   * invitation ni sa date de création. Attribuer un Profil déjà détenu retourne le compte inchangé
   * (le cas d'usage d'administration le refuse en conflit).
   */
  public UserAccount assignProfile(Profile profile) {
    Objects.requireNonNull(profile, "profile");
    if (profiles.contains(profile)) {
      return this;
    }
    EnumSet<Profile> updated = EnumSet.copyOf(profiles);
    updated.add(profile);
    return withProfiles(updated);
  }

  /**
   * Retire un Profil au compte. Le Profil self-service « Élève / Adhérent » ne peut jamais être
   * retiré ; retirer un Profil non détenu retourne le compte inchangé.
   */
  public UserAccount removeProfile(Profile profile) {
    Objects.requireNonNull(profile, "profile");
    if (profile == Profile.ELEVE_ADHERENT) {
      throw new IllegalArgumentException(
          "Le Profil « Élève / Adhérent » ne peut pas être retiré d'un Compte utilisateur");
    }
    if (!profiles.contains(profile)) {
      return this;
    }
    EnumSet<Profile> updated = EnumSet.copyOf(profiles);
    updated.remove(profile);
    return withProfiles(updated);
  }

  /** Désactive le compte ; désactiver un compte déjà désactivé est idempotent. */
  public UserAccount disable() {
    return withStatus(AccountStatus.DISABLED);
  }

  /** Réactive le compte ; réactiver un compte déjà actif est idempotent. */
  public UserAccount reactivate() {
    return withStatus(AccountStatus.ACTIVE);
  }

  private UserAccount withStatus(AccountStatus newStatus) {
    if (status == newStatus) {
      return this;
    }
    return new UserAccount(id, personId, subject, newStatus, invitationStatus, createdAt, profiles);
  }

  private UserAccount withProfiles(Collection<Profile> updatedProfiles) {
    return new UserAccount(
        id,
        personId,
        subject,
        status,
        invitationStatus,
        createdAt,
        normalizeProfiles(updatedProfiles));
  }

  private static String normalizeSubject(String raw) {
    Objects.requireNonNull(raw, "subject");
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException("Le sujet Keycloak d'un compte ne peut pas être vide");
    }
    if (trimmed.length() > MAX_SUBJECT_LENGTH) {
      throw new IllegalArgumentException(
          "Le sujet Keycloak dépasse la longueur maximale de " + MAX_SUBJECT_LENGTH);
    }
    return trimmed;
  }

  private static Set<Profile> normalizeProfiles(Collection<Profile> rawProfiles) {
    EnumSet<Profile> normalized = EnumSet.noneOf(Profile.class);
    if (rawProfiles != null) {
      for (Profile profile : rawProfiles) {
        normalized.add(Objects.requireNonNull(profile, "profile"));
      }
    }
    normalized.add(Profile.ELEVE_ADHERENT);
    return Collections.unmodifiableSet(normalized);
  }
}
