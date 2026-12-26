package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BootstrapFirstAdministratorUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000070");
  private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 1, 1);
  private static final BootstrapAdministratorCommand COMMAND =
      new BootstrapAdministratorCommand(
          "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test", "+33 6 00 00 00 00");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakePersonProvisioningPort persons = new FakePersonProvisioningPort();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final BootstrapFirstAdministratorUseCase useCase =
      new BootstrapFirstAdministratorUseCase(accounts, persons, identityProvider, auditLog);

  @Test
  void createsFirstAdministratorInKeycloakAndApplicationWithLinkedSubject() {
    BootstrapAdministratorResult result = useCase.bootstrap(COMMAND);

    assertThat(result.status()).isEqualTo(BootstrapStatus.CREATED);
    assertThat(result.personId()).isEqualTo(PERSON_ID);
    assertThat(result.subject()).isEqualTo("subject-created");
    assertThat(persons.drafts())
        .containsExactly(
            new PersonDraft(
                "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test", "+33 6 00 00 00 00"));
    assertThat(identityProvider.createdUsers())
        .containsExactly(
            new IdentityProviderUser("admin.premier@example.test", "Premier", "Admin"));
    assertThat(identityProvider.mfaSubjects()).containsExactly("subject-created");
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-created");

    UserAccount saved = accounts.findBySubject("subject-created").orElseThrow();
    assertThat(result.accountId()).isEqualTo(saved.id());
    assertThat(saved.personId()).isEqualTo(PERSON_ID);
    assertThat(saved.profiles()).containsExactly(Profile.ADMINISTRATEUR, Profile.ELEVE_ADHERENT);
    assertThat(saved.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(AuditActors.SYSTEM);
          assertThat(event.eventType()).isEqualTo(AuditEventType.FIRST_ADMINISTRATOR_BOOTSTRAPPED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
        });
  }

  @Test
  void reportsExistingAdministratorWithoutCreatingADuplicate() {
    UserAccount existing =
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000071"),
            "subject-existing",
            Set.of(Profile.ADMINISTRATEUR));
    accounts.add(existing);

    BootstrapAdministratorResult result = useCase.bootstrap(COMMAND);

    assertThat(result.status()).isEqualTo(BootstrapStatus.ALREADY_INITIALIZED);
    assertThat(result.accountId()).isEqualTo(existing.id());
    assertThat(result.personId()).isEqualTo(existing.personId());
    assertThat(result.subject()).isEqualTo("subject-existing");
    assertThat(persons.drafts()).isEmpty();
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void ignoresNonAdministratorAccountsWhenCheckingExistingState() {
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000072"),
            "subject-intervenant",
            Set.of(Profile.INTERVENANT)));

    BootstrapAdministratorResult result = useCase.bootstrap(COMMAND);

    assertThat(result.status()).isEqualTo(BootstrapStatus.CREATED);
    assertThat(accounts.findBySubject("subject-created")).isPresent();
  }

  @Test
  void reusesExistingKeycloakUserWithoutCreatingANewOne() {
    identityProvider.existingSubject = Optional.of("subject-existing-keycloak");

    BootstrapAdministratorResult result = useCase.bootstrap(COMMAND);

    assertThat(result.status()).isEqualTo(BootstrapStatus.CREATED);
    assertThat(result.subject()).isEqualTo("subject-existing-keycloak");
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.mfaSubjects()).containsExactly("subject-existing-keycloak");
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-existing-keycloak");
  }

  @Test
  void refusesWhenPersonAlreadyHasAnAccount() {
    UUID personId = UUID.fromString("00000000-0000-0000-0000-000000000073");
    accounts.add(UserAccount.create(personId, "subject-other", Set.of(Profile.INTERVENANT)));
    persons.person =
        new PersonSummary(personId, "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test");

    assertThatThrownBy(() -> useCase.bootstrap(COMMAND))
        .isInstanceOf(BootstrapConflictException.class)
        .hasMessageContaining("Personne");
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.activationSubjects()).isEmpty();
  }

  @Test
  void refusesWhenKeycloakSubjectIsAlreadyLinkedToAnotherAccount() {
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000074"),
            "subject-created",
            Set.of(Profile.INTERVENANT)));

    assertThatThrownBy(() -> useCase.bootstrap(COMMAND))
        .isInstanceOf(BootstrapConflictException.class)
        .hasMessageContaining("sujet");
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(accounts.findBySubject("subject-created"))
        .get()
        .extracting(UserAccount::personId)
        .isNotEqualTo(PERSON_ID);
  }

  @Test
  void leavesNoAccountWhenActivationEmailFails() {
    identityProvider.failActivation = true;

    assertThatThrownBy(() -> useCase.bootstrap(COMMAND))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("SMTP");
    assertThat(accounts.findBySubject("subject-created")).isEmpty();
    assertThat(accounts.saveCount()).isZero();
  }

  @Test
  void usesNormalizedPersonDataReturnedByProvisioningForExistingPerson() {
    UUID existingPersonId = UUID.fromString("00000000-0000-0000-0000-000000000075");
    persons.existing =
        new PersonSummary(
            existingPersonId, "AdminExistant", "Premier", BIRTH_DATE, "admin.premier@example.test");

    BootstrapAdministratorResult result = useCase.bootstrap(COMMAND);

    assertThat(result.personId()).isEqualTo(existingPersonId);
    assertThat(identityProvider.createdUsers())
        .containsExactly(
            new IdentityProviderUser("admin.premier@example.test", "Premier", "AdminExistant"));
  }

  private static final class FakePersonProvisioningPort implements PersonProvisioningPort {

    private final List<PersonDraft> drafts = new ArrayList<>();
    private PersonSummary existing;
    private PersonSummary person =
        new PersonSummary(PERSON_ID, "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test");

    List<PersonDraft> drafts() {
      return List.copyOf(drafts);
    }

    @Override
    public PersonSummary findOrCreate(PersonDraft draft) {
      drafts.add(draft);
      return existing != null ? existing : person;
    }
  }

  private static final class FakeIdentityProvider implements IdentityProviderPort {

    private final List<IdentityProviderUser> createdUsers = new ArrayList<>();
    private final List<String> mfaSubjects = new ArrayList<>();
    private final List<String> activationSubjects = new ArrayList<>();
    private Optional<String> existingSubject = Optional.empty();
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

    @Override
    public void revokeSessions(String subject) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void disableUser(String subject) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void enableUser(String subject) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void deleteUser(String subject) {
      throw new UnsupportedOperationException();
    }

    @Override
    public void anonymizeUser(String subject, IdentityProviderUser anonymousIdentity) {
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
      return "subject-created";
    }

    @Override
    public void sendActivationEmail(String subject) {
      if (failActivation) {
        throw new IllegalStateException("SMTP indisponible");
      }
      activationSubjects.add(subject);
    }

    @Override
    public void updateLoginEmail(String subject, String email) {
      throw new UnsupportedOperationException();
    }
  }
}
