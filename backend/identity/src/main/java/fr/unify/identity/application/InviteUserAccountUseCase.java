package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cas d'usage d'invitation d'un Compte utilisateur depuis une Personne (ADR 0021, ADR 0034, ADR
 * 0043) : crée l'utilisateur dans Keycloak via l'API Admin, impose le MFA TOTP selon les
 * métadonnées des Profils, déclenche l'e-mail d'action à usage unique, enregistre le Compte lié par
 * {@code sub} avec le Profil self-service et trace l'invitation dans le journal d'audit. Le compte
 * n'est enregistré qu'après le succès des appels Keycloak afin qu'aucun compte incohérent ne reste
 * en base. Un code de Profil inconnu renvoie {@code 404 PROFILE_NOT_FOUND}.
 */
public class InviteUserAccountUseCase {

  private final UserAccountRepository accounts;
  private final ProfileRepository profiles;
  private final PersonDirectoryPort persons;
  private final AuthorizationPort authorization;
  private final CurrentSubjectPort currentSubject;
  private final AccountInvitationProvisioner provisioner;

  public InviteUserAccountUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PersonDirectoryPort persons,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.profiles = Objects.requireNonNull(profiles, "profiles");
    this.persons = Objects.requireNonNull(persons, "persons");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.provisioner =
        new AccountInvitationProvisioner(
            accounts,
            profiles,
            Objects.requireNonNull(identityProvider, "identityProvider"),
            Objects.requireNonNull(auditLog, "auditLog"));
  }

  @Transactional
  public UserAccount invite(UUID personId, Collection<String> profileCodes) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_CREATE);
    validateProfiles(profileCodes);
    requireExistingProfiles(profileCodes);
    PersonSummary person =
        persons.findById(personId).orElseThrow(() -> new PersonNotFoundException(personId));
    if (accounts.existsByPersonId(personId)) {
      throw new UserAccountAlreadyExistsForPersonException(personId);
    }
    String actor = AccountAudit.requireAuthenticatedActor(currentSubject);
    return provisioner.provisionAndInvite(person, profileCodes, actor);
  }

  private void requireExistingProfiles(Collection<String> profileCodes) {
    List<String> normalized = profileCodes.stream().map(String::trim).toList();
    Map<String, Profile> found = profiles.findByCodes(normalized);
    for (String code : normalized) {
      if (!found.containsKey(code)) {
        throw new ProfileNotFoundException(code);
      }
    }
  }

  private static void validateProfiles(Collection<String> profileCodes) {
    if (profileCodes == null || profileCodes.isEmpty()) {
      throw new InvitationValidationException(
          List.of(new InvitationFieldError("profiles", "REQUIRED")));
    }
    if (profileCodes.stream().anyMatch(code -> code == null || code.isBlank())) {
      throw new InvitationValidationException(
          List.of(new InvitationFieldError("profiles", "INVALID_PROFILE")));
    }
  }
}
