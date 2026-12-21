package fr.unify.identity.infrastructure.persistence;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Entité JPA de la table {@code user_accounts}, séparée strictement du domaine (ADR 0035). */
@Entity
@Table(name = "user_accounts")
class UserAccountEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "person_id", nullable = false, updatable = false)
  private UUID personId;

  @Column(
      name = "subject",
      nullable = false,
      updatable = false,
      length = UserAccount.MAX_SUBJECT_LENGTH)
  private String subject;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private AccountStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "invitation_status", nullable = false, length = 20)
  private InvitationStatus invitationStatus;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(
      name = "user_account_profiles",
      joinColumns = @JoinColumn(name = "user_account_id"))
  @Column(name = "profile", nullable = false, length = 50)
  @Enumerated(EnumType.STRING)
  private Set<Profile> profiles = new HashSet<>();

  protected UserAccountEntity() {
    // Requis par Hibernate.
  }

  private UserAccountEntity(
      UUID id,
      UUID personId,
      String subject,
      AccountStatus status,
      InvitationStatus invitationStatus,
      Instant createdAt,
      Set<Profile> profiles) {
    this.id = id;
    this.personId = personId;
    this.subject = subject;
    this.status = status;
    this.invitationStatus = invitationStatus;
    this.createdAt = createdAt;
    this.profiles = new HashSet<>(profiles);
  }

  static UserAccountEntity from(UserAccount account) {
    return new UserAccountEntity(
        account.id(),
        account.personId(),
        account.subject(),
        account.status(),
        account.invitationStatus(),
        account.createdAt(),
        account.profiles());
  }

  UserAccount toDomain() {
    return UserAccount.reconstitute(
        id, personId, subject, status, invitationStatus, createdAt, profiles);
  }
}
