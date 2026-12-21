package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.AccessDeniedException;
import java.util.Objects;

/** Règles transverses de résolution du Compte utilisateur actif de l'utilisateur authentifié. */
final class AccountAccess {

  private AccountAccess() {}

  static String requireSubject(CurrentSubjectPort currentSubject) {
    Objects.requireNonNull(currentSubject, "currentSubject");
    return currentSubject
        .currentSubject()
        .orElseThrow(() -> new AccessDeniedException("Aucun utilisateur authentifié"));
  }

  static UserAccount requireActive(UserAccount account) {
    Objects.requireNonNull(account, "account");
    if (!account.isActive()) {
      throw new AccessDeniedException("Compte désactivé");
    }
    return account;
  }
}
