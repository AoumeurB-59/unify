package fr.unify.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.CurrentSubjectPort;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.InvalidPersonDraftException;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.FindOrCreatePersonUseCase;
import fr.unify.person.application.LinkedAccountAnonymizationPort;
import fr.unify.person.application.NewPerson;
import fr.unify.person.application.PersonAuditPort;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityPersonBridgeConfigurationTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1980, 1, 1);

  private final FindOrCreatePersonUseCase findOrCreatePerson =
      mock(FindOrCreatePersonUseCase.class);
  private final IdentityPersonBridgeConfiguration configuration =
      new IdentityPersonBridgeConfiguration();
  private final PersonProvisioningPort provisioning =
      configuration.personProvisioningPort(findOrCreatePerson);
  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");

  @Test
  void mapsPersonDraftToNewPersonAndReturnsSummary() {
    Person person =
        Person.reconstitute(
            UUID.fromString("00000000-0000-0000-0000-000000000102"),
            "Admin",
            "Premier",
            BIRTH_DATE,
            "admin.premier@example.test",
            null);
    when(findOrCreatePerson.findOrCreate(
            new NewPerson(
                "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test", "+33 6 00 00 00 00")))
        .thenReturn(person);

    var summary =
        provisioning.findOrCreate(
            new PersonDraft(
                "Admin", "Premier", BIRTH_DATE, "admin.premier@example.test", "+33 6 00 00 00 00"));

    assertThat(summary.id()).isEqualTo(person.id());
    assertThat(summary.lastName()).isEqualTo("Admin");
    assertThat(summary.firstName()).isEqualTo("Premier");
    assertThat(summary.birthDate()).isEqualTo(BIRTH_DATE);
    assertThat(summary.email()).isEqualTo("admin.premier@example.test");
  }

  @Test
  void bridgesCurrentActorFromIdentityCurrentSubject() {
    CurrentSubjectPort currentSubject = () -> Optional.of(" subject-admin ");

    assertThat(configuration.personCurrentActorPort(currentSubject).currentActor())
        .contains(" subject-admin ");
  }

  @Test
  void bridgesPersonAnonymizationToIdentityAuditLog() {
    AuditLogRecorder auditLog = mock(AuditLogRecorder.class);
    PersonAuditPort auditPort = configuration.personAuditPort(auditLog);

    auditPort.recordPersonAnonymized("subject-admin", PERSON_ID);

    verify(auditLog)
        .record(
            new AuditEvent(
                "subject-admin", AuditEventType.PERSON_ANONYMIZED, PERSON_ID, java.util.Map.of()));
  }

  @Test
  void anonymizesLinkedAccountIdentityInIdentityProviderWhenAccountExists() {
    UserAccountRepository accounts = mock(UserAccountRepository.class);
    IdentityProviderPort identityProvider = mock(IdentityProviderPort.class);
    UserAccount account = UserAccount.create(PERSON_ID, "subject-account", Set.of());
    when(accounts.findByPersonId(PERSON_ID)).thenReturn(Optional.of(account));
    LinkedAccountAnonymizationPort port =
        configuration.linkedAccountAnonymizationPort(accounts, identityProvider);

    port.anonymizeLinkedAccount(PERSON_ID, "anonyme-1@anonyme.invalid", "Anonymisé");

    verify(identityProvider)
        .anonymizeUser(
            "subject-account",
            new IdentityProviderUser("anonyme-1@anonyme.invalid", "Anonymisé", "Anonymisé"));
  }

  @Test
  void leavesIdentityProviderUntouchedWhenPersonHasNoAccount() {
    UserAccountRepository accounts = mock(UserAccountRepository.class);
    IdentityProviderPort identityProvider = mock(IdentityProviderPort.class);
    when(accounts.findByPersonId(PERSON_ID)).thenReturn(Optional.empty());
    LinkedAccountAnonymizationPort port =
        configuration.linkedAccountAnonymizationPort(accounts, identityProvider);

    port.anonymizeLinkedAccount(PERSON_ID, "anonyme-1@anonyme.invalid", "Anonymisé");

    verify(identityProvider, never()).anonymizeUser(any(), any());
  }

  @Test
  void translatesPersonValidationErrorsToIdentityOwnedException() {
    when(findOrCreatePerson.findOrCreate(
            new NewPerson("", "Premier", BIRTH_DATE, "pas-un-email", null)))
        .thenThrow(
            new PersonValidationException(
                List.of(
                    new PersonFieldError("lastName", "REQUIRED"),
                    new PersonFieldError("email", "INVALID_EMAIL"))));

    assertThatThrownBy(() ->
            provisioning.findOrCreate(
                new PersonDraft("", "Premier", BIRTH_DATE, "pas-un-email", null)))
        .isInstanceOf(InvalidPersonDraftException.class)
        .satisfies(exception -> {
          InvalidPersonDraftException invalid = (InvalidPersonDraftException) exception;
          assertThat(invalid.violations())
              .containsExactly(
                  new InvalidPersonDraftException.Violation("lastName", "REQUIRED"),
                  new InvalidPersonDraftException.Violation("email", "INVALID_EMAIL"));
        });
  }
}
