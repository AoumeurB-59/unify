package fr.unify.identity.application;

import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.util.Optional;
import java.util.UUID;

/** Port sortant de persistance des Comptes utilisateur. */
public interface UserAccountRepository {

  UserAccount save(UserAccount account);

  Optional<UserAccount> findBySubject(String subject);

  Optional<UserAccount> findByPersonId(UUID personId);

  boolean existsByPersonId(UUID personId);

  /** Retourne un Compte utilisateur portant le Profil demandé, s'il en existe au moins un. */
  Optional<UserAccount> findAnyByProfile(Profile profile);
}
