package fr.unify.identity.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class FakeIdentityProvider implements IdentityProviderPort {

  private final List<IdentityProviderUser> createdUsers = new ArrayList<>();
  private final List<String> mfaSubjects = new ArrayList<>();
  private final List<String> activationSubjects = new ArrayList<>();
  private final List<String> revokedSubjects = new ArrayList<>();
  private final List<String> disabledSubjects = new ArrayList<>();
  private final List<String> enabledSubjects = new ArrayList<>();
  private final List<String> deletedSubjects = new ArrayList<>();
  private final List<AnonymizedUser> anonymizedUsers = new ArrayList<>();
  private final List<UpdatedLoginEmail> updatedLoginEmails = new ArrayList<>();
  private Optional<String> existingSubject = Optional.empty();
  private boolean failActivation;
  private boolean failKeycloak;

  List<UpdatedLoginEmail> updatedLoginEmails() {
    return List.copyOf(updatedLoginEmails);
  }

  List<String> revokedSubjects() {
    return List.copyOf(revokedSubjects);
  }

  List<String> disabledSubjects() {
    return List.copyOf(disabledSubjects);
  }

  List<String> enabledSubjects() {
    return List.copyOf(enabledSubjects);
  }

  List<String> deletedSubjects() {
    return List.copyOf(deletedSubjects);
  }

  List<AnonymizedUser> anonymizedUsers() {
    return List.copyOf(anonymizedUsers);
  }

  void failKeycloak(boolean fail) {
    failKeycloak = fail;
  }

  List<IdentityProviderUser> createdUsers() {
    return List.copyOf(createdUsers);
  }

  List<String> mfaSubjects() {
    return List.copyOf(mfaSubjects);
  }

  List<String> activationSubjects() {
    return List.copyOf(activationSubjects);
  }

  void existingSubject(Optional<String> subject) {
    existingSubject = subject;
  }

  void failActivation(boolean fail) {
    failActivation = fail;
  }

  @Override
  public void revokeSessions(String subject) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : révocation");
    }
    revokedSubjects.add(subject);
  }

  @Override
  public void disableUser(String subject) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : désactivation");
    }
    disabledSubjects.add(subject);
  }

  @Override
  public void enableUser(String subject) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : réactivation");
    }
    enabledSubjects.add(subject);
  }

  @Override
  public void deleteUser(String subject) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : suppression");
    }
    deletedSubjects.add(subject);
  }

  @Override
  public void anonymizeUser(String subject, IdentityProviderUser anonymousIdentity) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : anonymisation");
    }
    anonymizedUsers.add(new AnonymizedUser(subject, anonymousIdentity));
  }

  @Override
  public void requireMfa(String subject) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : MFA");
    }
    mfaSubjects.add(subject);
  }

  @Override
  public Optional<String> findUserByEmail(String email) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : recherche");
    }
    return existingSubject;
  }

  @Override
  public void updateLoginEmail(String subject, String email) {
    if (failKeycloak) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : identité");
    }
    updatedLoginEmails.add(new UpdatedLoginEmail(subject, email));
  }

  @Override
  public String createUser(IdentityProviderUser user) {
    createdUsers.add(user);
    return "subject-created";
  }

  @Override
  public void sendActivationEmail(String subject) {
    if (failActivation) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : SMTP");
    }
    activationSubjects.add(subject);
  }

  record AnonymizedUser(String subject, IdentityProviderUser identity) {}

  record UpdatedLoginEmail(String subject, String email) {}
}
