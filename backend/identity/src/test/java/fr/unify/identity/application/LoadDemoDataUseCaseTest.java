package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.AuditActors;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LoadDemoDataUseCaseTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakeProfileRepository profiles = FakeProfileRepository.withBuiltIns();
  private final DemoPersonProvisioningPort persons = new DemoPersonProvisioningPort();
  private final DemoIdentityProvider identityProvider = new DemoIdentityProvider();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final LoadDemoDataUseCase useCase =
      new LoadDemoDataUseCase(accounts, profiles, persons, identityProvider, auditLog);

  @Test
  void loadsEntriesWithCumulativeProfilesAndSystemAudit() {
    List<DemoAccountSeed> seeds =
        List.of(
            seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR),
            seed("Demo", "Dounia", "eleve.demo@example.test", Profile.ELEVE_ADHERENT),
            seed("Demo", "Emile", "parent.demo@example.test", Profile.PARENT_RESPONSABLE_LEGAL));

    DemoDataLoadResult result = useCase.load(seeds);

    assertThat(result).isEqualTo(new DemoDataLoadResult(3, 0));
    assertThat(accounts.saveCount()).isEqualTo(3);
    assertThat(accounts.findBySubject("subject-1"))
        .get()
        .extracting(UserAccount::profiles)
        .isEqualTo(Set.of(Profile.ADMINISTRATEUR, Profile.ELEVE_ADHERENT));
    assertThat(accounts.findBySubject("subject-2"))
        .get()
        .extracting(UserAccount::profiles)
        .isEqualTo(Set.of(Profile.ELEVE_ADHERENT));
    assertThat(accounts.findBySubject("subject-3"))
        .get()
        .extracting(UserAccount::profiles)
        .isEqualTo(Set.of(Profile.PARENT_RESPONSABLE_LEGAL, Profile.ELEVE_ADHERENT));
    assertThat(identityProvider.createdUsers())
        .containsExactly(
            new IdentityProviderUser("admin.demo@example.test", "Amina", "Admin"),
            new IdentityProviderUser("eleve.demo@example.test", "Dounia", "Demo"),
            new IdentityProviderUser("parent.demo@example.test", "Emile", "Demo"));
    assertThat(identityProvider.activationSubjects())
        .containsExactly("subject-1", "subject-2", "subject-3");
    assertThat(auditLog.events())
        .hasSize(6)
        .allSatisfy(event -> assertThat(event.actor()).isEqualTo(AuditActors.SYSTEM));
    assertThat(auditLog.events())
        .extracting(AuditEvent::eventType)
        .containsExactly(
            AuditEventType.ACCOUNT_CREATED,
            AuditEventType.INVITATION_SENT,
            AuditEventType.ACCOUNT_CREATED,
            AuditEventType.INVITATION_SENT,
            AuditEventType.ACCOUNT_CREATED,
            AuditEventType.INVITATION_SENT);
    assertThat(auditLog.events().get(0).details())
        .containsEntry("profiles", "ADMINISTRATEUR,ELEVE_ADHERENT");
  }

  @Test
  void requiresMfaOnlyForPrivilegedProfiles() {
    List<DemoAccountSeed> seeds =
        List.of(
            seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR),
            seed("Demo", "Benoit", "personnel.demo@example.test", Profile.PERSONNEL_ADMINISTRATIF),
            seed("Demo", "Chloe", "intervenant.demo@example.test", Profile.INTERVENANT));

    useCase.load(seeds);

    assertThat(identityProvider.mfaSubjects()).containsExactly("subject-1", "subject-2");
  }

  @Test
  void replayingLoadSkipsExistingAccountsWithoutCallingIdentityProvider() {
    List<DemoAccountSeed> seeds =
        List.of(
            seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR),
            seed("Demo", "Chloe", "intervenant.demo@example.test", Profile.INTERVENANT));

    useCase.load(seeds);
    DemoDataLoadResult replay = useCase.load(seeds);

    assertThat(replay).isEqualTo(new DemoDataLoadResult(0, 2));
    assertThat(persons.findOrCreateCount()).isEqualTo(4);
    assertThat(accounts.saveCount()).isEqualTo(2);
    assertThat(identityProvider.createdUsers()).hasSize(2);
    assertThat(identityProvider.activationSubjects()).hasSize(2);
    assertThat(auditLog.events()).hasSize(4);
  }

  @Test
  void skipsOnlyAccountsAlreadyLinkedToAPerson() {
    PersonSummary existingPerson =
        new PersonSummary(
            UUID.fromString("00000000-0000-0000-0000-000000000101"),
            "Admin",
            "Amina",
            BIRTH_DATE,
            "admin.demo@example.test");
    persons.existing("admin.demo@example.test", existingPerson);
    accounts.add(
        UserAccount.create(
            existingPerson.id(), "subject-existing", Set.of(Profile.ADMINISTRATEUR)));

    DemoDataLoadResult result =
        useCase.load(
            List.of(
                seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR),
                seed("Demo", "Chloe", "intervenant.demo@example.test", Profile.INTERVENANT)));

    assertThat(result).isEqualTo(new DemoDataLoadResult(1, 1));
    assertThat(identityProvider.createdUsers())
        .containsExactly(
            new IdentityProviderUser("intervenant.demo@example.test", "Chloe", "Demo"));
  }

  @Test
  void reusesExistingKeycloakUserFoundByEmail() {
    identityProvider.existingSubject("admin.demo@example.test", "subject-existing-keycloak");

    DemoDataLoadResult result =
        useCase.load(
            List.of(seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR)));

    assertThat(result).isEqualTo(new DemoDataLoadResult(1, 0));
    assertThat(accounts.findBySubject("subject-existing-keycloak")).isPresent();
    assertThat(identityProvider.createdUsers()).isEmpty();
    assertThat(identityProvider.activationSubjects()).containsExactly("subject-existing-keycloak");
  }

  @Test
  void refusesWhenKeycloakSubjectIsAlreadyLinkedToAnotherAccount() {
    accounts.add(
        UserAccount.create(
            UUID.fromString("00000000-0000-0000-0000-000000000102"),
            "subject-existing-keycloak",
            Set.of(Profile.INTERVENANT)));
    identityProvider.existingSubject("admin.demo@example.test", "subject-existing-keycloak");

    assertThatThrownBy(() ->
            useCase.load(
                List.of(seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR))))
        .isInstanceOf(AccountSubjectConflictException.class);
    assertThat(accounts.saveCount()).isZero();
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void leavesNoAccountWhenActivationEmailFails() {
    identityProvider.failActivation(true);

    assertThatThrownBy(() ->
            useCase.load(
                List.of(seed("Admin", "Amina", "admin.demo@example.test", Profile.ADMINISTRATEUR))))
        .isInstanceOf(IdentityProviderException.class)
        .hasMessageContaining("SMTP");
    assertThat(accounts.saveCount()).isZero();
    assertThat(auditLog.events()).isEmpty();
  }

  @Test
  void rejectsNullSeedCollection() {
    assertThatThrownBy(() -> useCase.load(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejectsNullSeedEntry() {
    List<DemoAccountSeed> seeds = new ArrayList<>();
    seeds.add(null);

    assertThatThrownBy(() -> useCase.load(seeds)).isInstanceOf(NullPointerException.class);
  }

  private static DemoAccountSeed seed(
      String lastName, String firstName, String email, String profile) {
    return new DemoAccountSeed(
        new PersonDraft(lastName, firstName, BIRTH_DATE, email, "+33 6 00 00 00 00"),
        Set.of(profile));
  }

  private static final class DemoPersonProvisioningPort implements PersonProvisioningPort {

    private final Map<String, PersonSummary> peopleByEmail = new LinkedHashMap<>();
    private int findOrCreateCount;

    void existing(String email, PersonSummary person) {
      peopleByEmail.put(email, person);
    }

    int findOrCreateCount() {
      return findOrCreateCount;
    }

    @Override
    public PersonSummary findOrCreate(PersonDraft draft) {
      findOrCreateCount++;
      return peopleByEmail.computeIfAbsent(
          draft.email(),
          email ->
              new PersonSummary(
                  UUID.nameUUIDFromBytes(email.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                  draft.lastName(),
                  draft.firstName(),
                  draft.birthDate(),
                  email));
    }
  }

  private static final class DemoIdentityProvider implements IdentityProviderPort {

    private final Map<String, String> subjectsByEmail = new LinkedHashMap<>();
    private final List<IdentityProviderUser> createdUsers = new ArrayList<>();
    private final List<String> mfaSubjects = new ArrayList<>();
    private final List<String> activationSubjects = new ArrayList<>();
    private int sequence;
    private boolean failActivation;

    void existingSubject(String email, String subject) {
      subjectsByEmail.put(email, subject);
    }

    void failActivation(boolean fail) {
      failActivation = fail;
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
      return Optional.ofNullable(subjectsByEmail.get(email));
    }

    @Override
    public String createUser(IdentityProviderUser user) {
      createdUsers.add(user);
      String subject = "subject-" + (++sequence);
      subjectsByEmail.put(user.email(), subject);
      return subject;
    }

    @Override
    public void sendActivationEmail(String subject) {
      if (failActivation) {
        throw new IdentityProviderException("API Admin Keycloak indisponible : SMTP");
      }
      activationSubjects.add(subject);
    }

    @Override
    public void updateLoginEmail(String subject, String email) {
      throw new UnsupportedOperationException();
    }
  }
}
