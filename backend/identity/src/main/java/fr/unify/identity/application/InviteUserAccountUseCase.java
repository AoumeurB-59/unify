package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.MfaPolicy;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'invitation d'un Compte utilisateur depuis une Personne (ADR 0021, ADR 0034) : crée
 * l'utilisateur dans Keycloak via l'API Admin, impose le MFA TOTP selon les Profils, déclenche
 * l'e-mail d'action à usage unique, enregistre le Compte lié par {@code sub} avec le Profil
 * self-service et trace l'invitation dans le journal d'audit. Le compte n'est enregistré qu'après
 * le succès des appels Keycloak afin qu'aucun compte incohérent ne reste en base.
 */
public class InviteUserAccountUseCase {

  private final UserAccountRepository accounts;
  private final PersonDirectoryPort persons;
  private final IdentityProviderPort identityProvider;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AuditLogRecorder auditLog;

  public InviteUserAccountUseCase(
      UserAccountRepository accounts,
      PersonDirectoryPort persons,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.persons = Objects.requireNonNull(persons, "persons");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public UserAccount invite(UUID personId, Collection<Profile> profiles) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_CREATE);
    validateProfiles(profiles);
    PersonSummary person =
        persons.findById(personId).orElseThrow(() -> new PersonNotFoundException(personId));
    if (accounts.existsByPersonId(personId)) {
      throw new UserAccountAlreadyExistsForPersonException(personId);
    }
    String subject =
        identityProvider
            .findUserByEmail(person.email())
            .orElseGet(() ->
                identityProvider.createUser(
                    new IdentityProviderUser(
                        person.email(), person.firstName(), person.lastName())));
    if (accounts.findBySubject(subject).isPresent()) {
      throw new AccountSubjectConflictException(subject);
    }
    UserAccount account = UserAccount.create(personId, subject, profiles);
    if (MfaPolicy.requiresMfa(account.profiles())) {
      identityProvider.requireMfa(subject);
    }
    identityProvider.sendActivationEmail(subject);
    UserAccount saved = accounts.save(account);
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.ACCOUNT_CREATED, saved));
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.INVITATION_SENT, saved));
    return saved;
  }

  private static void validateProfiles(Collection<Profile> profiles) {
    if (profiles == null || profiles.isEmpty()) {
      throw new InvitationValidationException(
          List.of(new InvitationFieldError("profiles", "REQUIRED")));
    }
    if (profiles.stream().anyMatch(Objects::isNull)) {
      throw new InvitationValidationException(
          List.of(new InvitationFieldError("profiles", "INVALID_PROFILE")));
    }
  }
}
