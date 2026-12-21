package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;

/**
 * Cas d'usage de création d'un Compte utilisateur pour une Personne, en imposant au plus un compte
 * par Personne et l'auto-attribution du Profil self-service (via le domaine).
 */
public final class CreateUserAccountUseCase {

  private final UserAccountRepository accounts;

  public CreateUserAccountUseCase(UserAccountRepository accounts) {
    this.accounts = Objects.requireNonNull(accounts, "accounts");
  }

  public UserAccount create(UUID personId, String subject, Collection<Profile> profiles) {
    Objects.requireNonNull(personId, "personId");
    UserAccount account = UserAccount.create(personId, subject, profiles);
    if (accounts.existsByPersonId(personId)) {
      throw new UserAccountAlreadyExistsForPersonException(personId);
    }
    return accounts.save(account);
  }
}
