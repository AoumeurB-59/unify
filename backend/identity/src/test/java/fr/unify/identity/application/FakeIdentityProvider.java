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
  private Optional<String> existingSubject = Optional.empty();
  private boolean failActivation;
  private boolean failLifecycle;

  List<String> revokedSubjects() {
    return List.copyOf(revokedSubjects);
  }

  List<String> disabledSubjects() {
    return List.copyOf(disabledSubjects);
  }

  List<String> enabledSubjects() {
    return List.copyOf(enabledSubjects);
  }

  void failLifecycle(boolean fail) {
    failLifecycle = fail;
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
    if (failLifecycle) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : révocation");
    }
    revokedSubjects.add(subject);
  }

  @Override
  public void disableUser(String subject) {
    if (failLifecycle) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : désactivation");
    }
    disabledSubjects.add(subject);
  }

  @Override
  public void enableUser(String subject) {
    if (failLifecycle) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : réactivation");
    }
    enabledSubjects.add(subject);
  }

  @Override
  public void requireMfa(String subject) {
    if (failLifecycle) {
      throw new IdentityProviderException("API Admin Keycloak indisponible : MFA");
    }
    mfaSubjects.add(subject);
  }

  @Override
  public Optional<String> findUserByEmail(String email) {
    return existingSubject;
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
}
