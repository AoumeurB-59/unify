package fr.unify.identity.application;

import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.MfaPolicy;
import fr.unify.identity.domain.UserAccount;
import java.util.Collection;
import java.util.Objects;

/**
 * Provisionne un Compte utilisateur invité : réutilise ou crée l'utilisateur Keycloak sans mot de
 * passe, impose le MFA TOTP selon les métadonnées des Profils, déclenche l'e-mail d'action à usage
 * unique, enregistre le Compte lié par {@code sub} puis trace la création et l'invitation dans le
 * journal d'audit (ADR 0021, ADR 0034, ADR 0043). L'appelant vérifie au préalable l'absence de
 * Compte pour la Personne et l'existence des Profils.
 */
final class AccountInvitationProvisioner {

  private final UserAccountRepository accounts;
  private final ProfileRepository profiles;
  private final IdentityProviderPort identityProvider;
  private final AuditLogRecorder auditLog;

  AccountInvitationProvisioner(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      IdentityProviderPort identityProvider,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.identityProvider = Objects.requireNonNull(identityProvider, "identityProvider");
    this.auditLog = Objects.requireNonNull(auditLog, "auditLog");
  }

  UserAccount provisionAndInvite(
      PersonSummary person, Collection<String> profileCodes, String actor) {
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(profileCodes, "profileCodes");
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
    UserAccount account = UserAccount.create(person.id(), subject, profileCodes);
    if (MfaPolicy.requiresMfa(profiles.findByCodes(account.profiles()).values())) {
      identityProvider.requireMfa(subject);
    }
    identityProvider.sendActivationEmail(subject);
    UserAccount saved = accounts.save(account);
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.ACCOUNT_CREATED, saved));
    auditLog.record(AccountAudit.profilesEvent(actor, AuditEventType.INVITATION_SENT, saved));
    return saved;
  }
}
