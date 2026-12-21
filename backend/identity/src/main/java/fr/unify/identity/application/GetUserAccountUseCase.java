package fr.unify.identity.application;

import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AuthorizationPort;
import java.util.Objects;
import java.util.UUID;

/** Cas d'usage de consultation du Compte utilisateur rattaché à une Personne. */
public class GetUserAccountUseCase {

  private final UserAccountRepository accounts;
  private final AuthorizationPort authorization;

  public GetUserAccountUseCase(UserAccountRepository accounts, AuthorizationPort authorization) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.authorization = Objects.requireNonNull(authorization, "authorization");
  }

  public UserAccount getForPerson(UUID personId) {
    Objects.requireNonNull(personId, "personId");
    authorization.require(IdentityPermissions.ACCOUNT_READ);
    return accounts
        .findByPersonId(personId)
        .orElseThrow(() -> new AccountNotFoundException(personId));
  }
}
