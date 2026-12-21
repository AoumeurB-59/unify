package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

/**
 * Cas d'usage de création d'un Compte utilisateur pour une Personne, en exigeant la permission
 * {@code identity/account/CREATE}, en imposant au plus un compte par Personne et en laissant le
 * domaine attribuer automatiquement le Profil self-service.
 */
public final class CreateUserAccountUseCase {

  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;

  public CreateUserAccountUseCase(UserAccountRepository accounts, AuthorizationPort authorization) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public UserAccount create(UUID personId, String subject, Collection<Profile> profiles) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_CREATE);
    UserAccount account = UserAccount.create(personId, subject, profiles);
    if (accounts.existsByPersonId(personId)) {
      throw new UserAccountAlreadyExistsForPersonException(personId);
    }
    return accounts.save(account);
  }
}
