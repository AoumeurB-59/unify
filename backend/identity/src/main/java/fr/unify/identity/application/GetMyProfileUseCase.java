package fr.unify.identity.application;

import fr.unify.identity.domain.UserAccount;
import java.util.Objects;

/** Cas d'usage « mon profil » : retourne l'identité, l'e-mail et les Profils de l'utilisateur. */
public final class GetMyProfileUseCase {

  private final CurrentSubjectPort currentSubject;
  private final UserAccountRepository accounts;
  private final PersonDirectoryPort personDirectory;

  public GetMyProfileUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory) {
    this.currentSubject = Objects.requireNonNull(currentSubject, "currentSubject");
    this.accounts = Objects.requireNonNull(accounts, "accounts");
    this.personDirectory = Objects.requireNonNull(personDirectory, "personDirectory");
  }

  public MyProfile get() {
    String subject = AccountAccess.requireSubject(currentSubject);
    UserAccount account =
        AccountAccess.requireActive(
            accounts
                .findBySubject(subject)
                .orElseThrow(() -> new AccountNotFoundException(subject)));
    PersonSummary person =
        personDirectory
            .findById(account.personId())
            .orElseThrow(() ->
                new IllegalStateException(
                    "Personne introuvable pour le Compte utilisateur " + account.id()));
    return new MyProfile(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        account.profiles());
  }
}
