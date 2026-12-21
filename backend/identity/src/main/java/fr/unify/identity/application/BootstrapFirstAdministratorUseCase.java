package fr.unify.identity.application;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

/**
 * Commande d'amorçage du premier Administrateur (ADR 0032) : idempotente, elle ne crée rien si un
 * Compte portant le Profil Administrateur existe déjà. Sinon elle retrouve ou crée la Personne,
 * réutilise ou crée l'utilisateur Keycloak par son e-mail, lui impose le MFA et lui envoie le lien
 * d'activation à usage unique, puis enregistre le Compte utilisateur lié par {@code sub} avec le
 * Profil Administrateur (le Profil self-service étant attribué par le domaine) et consigne l'action
 * dans le journal d'audit (ADR 0030).
 */
public class BootstrapFirstAdministratorUseCase {

  private final UserAccountRepository accounts;
  private final PersonProvisioningPort persons;
  private final IdentityProviderPort identityProvider;
  private final AuditLogRecorder auditLog;

  public BootstrapFirstAdministratorUseCase(
      UserAccountRepository accounts,
      PersonProvisioningPort persons,
      IdentityProviderPort identityProvider,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.persons = Objects.requireNonNull(persons, "persons");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  @Transactional
  public BootstrapAdministratorResult bootstrap(BootstrapAdministratorCommand command) {
    Objects.requireNonNull(command, "command");
    Optional<UserAccount> existing = accounts.findAnyByProfile(Profile.ADMINISTRATEUR);
    if (existing.isPresent()) {
      return toResult(BootstrapStatus.ALREADY_INITIALIZED, existing.get());
    }

    PersonSummary person =
        persons.findOrCreate(
            new PersonDraft(
                command.lastName(),
                command.firstName(),
                command.birthDate(),
                command.email(),
                command.phone()));
    if (accounts.existsByPersonId(person.id())) {
      throw new BootstrapConflictException(
          "Un Compte utilisateur existe déjà pour la Personne : " + person.id());
    }

    String subject =
        identityProvider
            .findUserByEmail(person.email())
            .orElseGet(() ->
                identityProvider.createUser(
                    new IdentityProviderUser(
                        person.email(), person.firstName(), person.lastName())));
    if (accounts.findBySubject(subject).isPresent()) {
      throw new BootstrapConflictException(
          "Le sujet Keycloak est déjà lié à un Compte utilisateur : " + subject);
    }

    identityProvider.requireMfa(subject);
    identityProvider.sendActivationEmail(subject);
    UserAccount saved =
        accounts.save(UserAccount.create(person.id(), subject, Set.of(Profile.ADMINISTRATEUR)));
    auditLog.record(
        new AuditEvent(
            AuditActors.SYSTEM,
            AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED,
            person.id(),
            Map.of()));
    return toResult(BootstrapStatus.CREATED, saved);
  }

  private static BootstrapAdministratorResult toResult(
      BootstrapStatus status, UserAccount account) {
    return new BootstrapAdministratorResult(
        status, account.id(), account.personId(), account.subject());
  }
}
