package fr.unify.identity.domain;

import fr.unify.shared.domain.Permission;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Compte utilisateur (ADR 0021, ADR 0022) : rattaché à une Personne par son identifiant et lié au
 * sujet Keycloak {@code sub}. Il porte des codes de Profils cumulables ; le Profil « Élève /
 * Adhérent » (self-service) est toujours attribué et jamais retirable.
 */
public final class UserAccount {

  public static final int MAX_SUBJECT_LENGTH = 255;

  private final UUID id;
  private final UUID personId;
  private final String subject;
  private final AccountStatus status;
  private final InvitationStatus invitationStatus;
  private final Instant createdAt;
  private final Set<String> profiles;

  private UserAccount(
      UUID id,
      UUID personId,
      String subject,
      AccountStatus status,
      InvitationStatus invitationStatus,
      Instant createdAt,
      Set<String> profiles) {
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
  public static UserAccount create(UUID personId, String subject, Collection<String> profiles) {
    Objects.requireNonNull(personId, "personId");
    String normalizedSubject = normalizeSubject(subject);
    return new UserAccount(
        UUID.randomUUID(),
        personId,
        normalizedSubject,
        AccountStatus.ACTIVE,
        InvitationStatus.PENDING,
        Instant.now(),
        ProfileCodes.normalize(profiles));
  }

  /** Reconstitue un Compte utilisateur lu depuis la persistance (données déjà validées). */
  public static UserAccount reconstitute(
      UUID id,
      UUID personId,
      String subject,
      AccountStatus status,
      InvitationStatus invitationStatus,
      Instant createdAt,
      Collection<String> profiles) {
    return new UserAccount(
        id,
        personId,
        normalizeSubject(subject),
        status,
        invitationStatus,
        createdAt,
        ProfileCodes.normalize(profiles));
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

  /** Codes des Profils du compte, triés dans l'ordre canonique et incluant le self-service. */
  public Set<String> profiles() {
    return profiles;
  }

  public boolean isActive() {
    return status == AccountStatus.ACTIVE;
  }

  public boolean hasProfile(String profileCode) {
    return profiles.contains(ProfileCodes.normalizeCode(profileCode));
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
  public Set<Permission> effectivePermissions(Map<String, Set<Permission>> permissionsByProfile) {
    return EffectivePermissions.union(profiles, permissionsByProfile);
  }

  /**
   * Attribue un Profil supplémentaire au compte sans modifier son identité, son état, son
   * invitation ni sa date de création. Attribuer un Profil déjà détenu retourne le compte inchangé
   * (le cas d'usage d'administration le refuse en conflit).
   */
  public UserAccount assignProfile(String profileCode) {
    String normalized = ProfileCodes.normalizeCode(profileCode);
    if (profiles.contains(normalized)) {
      return this;
    }
    Set<String> updated = new LinkedHashSet<>(profiles);
    updated.add(normalized);
    return withProfiles(updated);
  }

  /**
   * Retire un Profil au compte. Le Profil self-service « Élève / Adhérent » ne peut jamais être
   * retiré ; retirer un Profil non détenu retourne le compte inchangé.
   */
  public UserAccount removeProfile(String profileCode) {
    String normalized = ProfileCodes.normalizeCode(profileCode);
    if (Profile.ELEVE_ADHERENT.equals(normalized)) {
      throw new IllegalArgumentException(
          "Le Profil « Élève / Adhérent » ne peut pas être retiré d'un Compte utilisateur");
    }
    if (!profiles.contains(normalized)) {
      return this;
    }
    Set<String> updated = new LinkedHashSet<>(profiles);
    updated.remove(normalized);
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

  private UserAccount withProfiles(Collection<String> updatedProfiles) {
    return new UserAccount(
        id,
        personId,
        subject,
        status,
        invitationStatus,
        createdAt,
        ProfileCodes.normalize(updatedProfiles));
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
}
