package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.MfaPolicy;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Collection;
import java.util.Objects;

/**
 * Provisionne un Compte utilisateur invité : réutilise ou crée l'utilisateur Keycloak sans mot de
 * passe, impose le MFA TOTP selon les Profils, déclenche l'e-mail d'action à usage unique,
 * enregistre le Compte lié par {@code sub} puis trace la création et l'invitation dans le journal
 * d'audit (ADR 0021, ADR 0034). L'appelant vérifie au préalable l'absence de Compte pour la
 * Personne.
 */
final class AccountInvitationProvisioner {

  private final UserAccountRepository accounts;
  private final IdentityProviderPort identityProvider;
  private final AuditLogRecorder auditLog;

  AccountInvitationProvisioner(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  UserAccount provisionAndInvite(PersonSummary person, Collection<Profile> profiles, String actor) {
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(profiles, "profiles");
    Objects.requireNonNull(actor, "actor");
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
    UserAccount account = UserAccount.create(person.id(), subject, profiles);
    if (MfaPolicy.requiresMfa(account.profiles())) {
      identityProvider.requireMfa(subject);
    }
    identityProvider.sendActivationEmail(subject);
    UserAccount saved = accounts.save(account);
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.ACCOUNT_CREATED, saved));
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.INVITATION_SENT, saved));
    return saved;
  }
}
