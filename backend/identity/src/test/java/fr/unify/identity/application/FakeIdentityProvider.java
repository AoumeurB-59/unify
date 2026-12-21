package fr.unify.identity.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class FakeIdentityProvider implements IdentityProviderPort {

  private final List<IdentityProviderUser> createdUsers = new ArrayList<>();
  private final List<String> mfaSubjects = new ArrayList<>();
  private final List<String> activationSubjects = new ArrayList<>();
  private Optional<String> existingSubject = Optional.empty();
  private String createdSubject = "subject-created";
  private boolean failActivation;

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

  void createdSubject(String subject) {
    createdSubject = subject;
  }

  void failActivation(boolean fail) {
    failActivation = fail;
  }

  @Override
  public void revokeSessions(String subject) {
    throw new UnsupportedOperationException();
  }

  @Override
  public void requireMfa(String subject) {
    mfaSubjects.add(subject);
  }

  @Override
  public Optional<String> findUserByEmail(String email) {
    return existingSubject;
  }

  @Override
  public String createUser(IdentityProviderUser user) {
    createdUsers.add(user);
    return createdSubject;
  }

  @Override
  public void sendActivationEmail(String subject) {
    if (failActivation) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : SMTP");
    }
    activationSubjects.add(subject);
  }
}
