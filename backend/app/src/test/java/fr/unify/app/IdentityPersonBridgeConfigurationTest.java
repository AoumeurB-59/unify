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
import fr.unify.identity.application.CancelAdministrativeEmailChangeUseCase;
import fr.unify.identity.application.CurrentSubjectPort;
import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.InvalidPersonDraftException;
import fr.unify.identity.application.PendingEmailChange;
import fr.unify.identity.application.PendingEmailChangeLookup;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonEmailAlreadyExistsException;
import fr.unify.identity.application.PersonEmailAvailabilityUseCase;
import fr.unify.identity.application.PersonEmailDirectoryPort;
import fr.unify.identity.application.PersonEmailInfo;
import fr.unify.identity.application.PersonEmailUpdatePort;
import fr.unify.identity.application.PersonProfileAnonymizedException;
import fr.unify.identity.application.PersonProfileUpdate;
import fr.unify.identity.application.PersonProfileUpdatePort;
import fr.unify.identity.application.PersonProfileValidationException;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.RequestAdministrativeEmailChangeUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.UserAccount;
import fr.unify.person.application.ChangePersonEmailUseCase;
import fr.unify.person.application.DuplicatePersonEmailException;
import fr.unify.person.application.FindOrCreatePersonUseCase;
import fr.unify.person.application.LinkedAccountAnonymizationPort;
import fr.unify.person.application.LinkedEmailChangeCleanupPort;
import fr.unify.person.application.NewPerson;
import fr.unify.person.application.PendingEmailChangeView;
import fr.unify.person.application.PersonAuditPort;
import fr.unify.person.application.PersonEmailAdministrationPort;
import fr.unify.person.application.PersonIdentityProviderUnavailableException;
import fr.unify.person.application.PersonNotFoundException;
import fr.unify.person.application.PersonPendingEmailPort;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.application.UpdatePerson;
import fr.unify.person.application.UpdatePersonDetailsUseCase;
import fr.unify.person.application.ValidatedEmailChange;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.person.domain.PersonValidationException;
import java.time.Instant;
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
            "+33 6 00 00 00 00",
            false);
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
    assertThat(summary.phone()).isEqualTo("+33 6 00 00 00 00");
  }

  @Test
  void bridgesProfileUpdateAndMapsUpdatedPersonSummary() {
    UpdatePersonDetailsUseCase updatePersonDetails = mock(UpdatePersonDetailsUseCase.class);
    LocalDate newBirthDate = LocalDate.of(1991, 6, 15);
    Person updated =
        Person.reconstitute(
            PERSON_ID, "Martin", "Claire", newBirthDate, "admin.premier@example.test", null, false);
    when(updatePersonDetails.update(
            PERSON_ID, new UpdatePerson(" Martin ", "Claire", newBirthDate, null)))
        .thenReturn(
            new PersonUpdate(updated, List.of("lastName", "firstName", "birthDate", "phone")));

    PersonProfileUpdatePort port = configuration.personProfileUpdatePort(updatePersonDetails);
    var result =
        port.update(PERSON_ID, new PersonProfileUpdate(" Martin ", "Claire", newBirthDate, null));

    assertThat(result.person().lastName()).isEqualTo("Martin");
    assertThat(result.person().firstName()).isEqualTo("Claire");
    assertThat(result.person().phone()).isNull();
    assertThat(result.person().birthDate()).isEqualTo(newBirthDate);
    assertThat(result.changedFields())
        .containsExactly("lastName", "firstName", "birthDate", "phone");
  }

  @Test
  void bridgesProfileValidationErrorsToIdentityOwnedException() {
    UpdatePersonDetailsUseCase updatePersonDetails = mock(UpdatePersonDetailsUseCase.class);
    when(updatePersonDetails.update(PERSON_ID, new UpdatePerson("", "Claire", BIRTH_DATE, null)))
        .thenThrow(
            new PersonValidationException(List.of(new PersonFieldError("lastName", "REQUIRED"))));
    PersonProfileUpdatePort port = configuration.personProfileUpdatePort(updatePersonDetails);

    assertThatThrownBy(
            () -> port.update(PERSON_ID, new PersonProfileUpdate("", "Claire", BIRTH_DATE, null)))
        .isInstanceOf(PersonProfileValidationException.class)
        .satisfies(exception -> {
          PersonProfileValidationException invalid = (PersonProfileValidationException) exception;
          assertThat(invalid.errors())
              .containsExactly(
                  new fr.unify.identity.application.PersonProfileFieldError(
                      "lastName", "REQUIRED"));
        });
  }

  @Test
  void bridgesAnonymizedPersonRefusalToIdentityOwnedException() {
    UpdatePersonDetailsUseCase updatePersonDetails = mock(UpdatePersonDetailsUseCase.class);
    when(updatePersonDetails.update(
            PERSON_ID, new UpdatePerson("Martin", "Claire", BIRTH_DATE, null)))
        .thenThrow(new PersonAnonymizedException(PERSON_ID));
    PersonProfileUpdatePort port = configuration.personProfileUpdatePort(updatePersonDetails);

    assertThatThrownBy(() ->
            port.update(PERSON_ID, new PersonProfileUpdate("Martin", "Claire", BIRTH_DATE, null)))
        .isInstanceOf(PersonProfileAnonymizedException.class);
  }

  @Test
  void failsWithIllegalStateWhenPersonOfAccountIsMissing() {
    UpdatePersonDetailsUseCase updatePersonDetails = mock(UpdatePersonDetailsUseCase.class);
    when(updatePersonDetails.update(
            PERSON_ID, new UpdatePerson("Martin", "Claire", BIRTH_DATE, null)))
        .thenThrow(new PersonNotFoundException(PERSON_ID));
    PersonProfileUpdatePort port = configuration.personProfileUpdatePort(updatePersonDetails);

    assertThatThrownBy(() ->
            port.update(PERSON_ID, new PersonProfileUpdate("Martin", "Claire", BIRTH_DATE, null)))
        .isInstanceOf(IllegalStateException.class)
        .hasCauseInstanceOf(PersonNotFoundException.class);
  }

  @Test
  void bridgesEmailUpdateToPersonUseCase() {
    ChangePersonEmailUseCase changePersonEmail = mock(ChangePersonEmailUseCase.class);
    Person updated =
        Person.reconstitute(
            PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "nouvelle@example.test", null, false);
    when(changePersonEmail.changeEmail(PERSON_ID, "nouvelle@example.test"))
        .thenReturn(new PersonUpdate(updated, List.of("email")));
    PersonEmailUpdatePort port = configuration.personEmailUpdatePort(changePersonEmail);

    port.updateEmail(PERSON_ID, "nouvelle@example.test");

    verify(changePersonEmail).changeEmail(PERSON_ID, "nouvelle@example.test");
  }

  @Test
  void bridgesEmailUpdateRefusalsAndConflictsToIdentityOwnedExceptions() {
    ChangePersonEmailUseCase changePersonEmail = mock(ChangePersonEmailUseCase.class);
    when(changePersonEmail.changeEmail(PERSON_ID, "nouvelle@example.test"))
        .thenThrow(new PersonAnonymizedException(PERSON_ID));
    PersonEmailUpdatePort port = configuration.personEmailUpdatePort(changePersonEmail);

    assertThatThrownBy(() -> port.updateEmail(PERSON_ID, "nouvelle@example.test"))
        .isInstanceOf(PersonProfileAnonymizedException.class);

    when(changePersonEmail.changeEmail(PERSON_ID, "prise@example.test"))
        .thenThrow(new DuplicatePersonEmailException("prise@example.test"));

    assertThatThrownBy(() -> port.updateEmail(PERSON_ID, "prise@example.test"))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);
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
  void bridgesPersonUpdateToIdentityAuditLogWithChangedFieldNamesOnly() {
    AuditLogRecorder auditLog = mock(AuditLogRecorder.class);
    fr.unify.person.application.PersonUpdateAuditPort auditPort =
        configuration.personUpdateAuditPort(auditLog);

    auditPort.recordPersonUpdated("subject-admin", PERSON_ID, List.of("lastName", "phone"));

    verify(auditLog)
        .record(
            new AuditEvent(
                "subject-admin",
                AuditEventType.PERSON_UPDATED,
                PERSON_ID,
                java.util.Map.of("fields", "lastName,phone")));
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
  void bridgesPersonEmailDirectoryLookupAndUniquenessCheck() {
    PersonRepository persons = mock(PersonRepository.class);
    Person person =
        Person.reconstitute(
            PERSON_ID, "Dupont", "Marie", BIRTH_DATE, "marie.dupont@example.test", null, false);
    Person anonymized =
        Person.reconstitute(
            PERSON_ID, "Anonymisé", "Anonymisé", BIRTH_DATE, "anonyme@anonyme.invalid", null, true);
    when(persons.findById(PERSON_ID)).thenReturn(Optional.of(person));
    when(persons.findByEmail("marie.dupont@example.test")).thenReturn(Optional.of(person));
    when(persons.findByEmail("autre@example.test")).thenReturn(Optional.empty());
    PersonEmailDirectoryPort port = configuration.personEmailDirectoryPort(persons);

    assertThat(port.findByPersonId(PERSON_ID))
        .contains(new PersonEmailInfo("marie.dupont@example.test", false));
    assertThat(port.existsByEmailOtherThan("marie.dupont@example.test", PERSON_ID)).isFalse();
    assertThat(port.existsByEmailOtherThan("marie.dupont@example.test", UUID.randomUUID()))
        .isTrue();
    assertThat(port.existsByEmailOtherThan("autre@example.test", PERSON_ID)).isFalse();

    when(persons.findById(PERSON_ID)).thenReturn(Optional.of(anonymized));
    assertThat(port.findByPersonId(PERSON_ID))
        .contains(new PersonEmailInfo("anonyme@anonyme.invalid", true));
  }

  @Test
  void bridgesPendingEmailChangeCleanupOnAnonymization() {
    EmailChangeRequestRepository emailChanges = mock(EmailChangeRequestRepository.class);
    LinkedEmailChangeCleanupPort port = configuration.linkedEmailChangeCleanupPort(emailChanges);

    port.removePendingEmailChange(PERSON_ID);

    verify(emailChanges).deleteByPersonId(PERSON_ID);
  }

  @Test
  void bridgesPendingEmailChangeLookupToPersonView() {
    PendingEmailChangeLookup lookup = mock(PendingEmailChangeLookup.class);
    Instant expiresAt = Instant.parse("2026-12-27T10:00:00Z");
    when(lookup.find(PERSON_ID))
        .thenReturn(Optional.of(new PendingEmailChange("nouvelle@example.test", expiresAt)));
    PersonPendingEmailPort port = configuration.personPendingEmailPort(lookup);

    assertThat(port.findByPersonId(PERSON_ID))
        .contains(new PendingEmailChangeView("nouvelle@example.test", expiresAt));
    when(lookup.find(PERSON_ID)).thenReturn(Optional.empty());
    assertThat(port.findByPersonId(PERSON_ID)).isEmpty();
  }

  @Test
  void bridgesAdministrativeEmailValidationAccountLookupDeferredRequestAndCancel() {
    UserAccountRepository accounts = mock(UserAccountRepository.class);
    RequestAdministrativeEmailChangeUseCase requestUseCase =
        mock(RequestAdministrativeEmailChangeUseCase.class);
    CancelAdministrativeEmailChangeUseCase cancelUseCase =
        mock(CancelAdministrativeEmailChangeUseCase.class);
    PersonEmailAvailabilityUseCase availability = mock(PersonEmailAvailabilityUseCase.class);
    PersonEmailAdministrationPort port =
        configuration.personEmailAdministrationPort(
            accounts, requestUseCase, cancelUseCase, availability);
    Instant expiresAt = Instant.parse("2026-12-27T10:00:00Z");

    assertThat(port.validateEmailChange("  Nouvelle.Adresse@Example.TEST ", "ar"))
        .isEqualTo(new ValidatedEmailChange("nouvelle.adresse@example.test", "ar"));
    assertThat(port.validateEmailChange("  nouvelle.en@example.test ", "en"))
        .isEqualTo(new ValidatedEmailChange("nouvelle.en@example.test", "en"));
    assertThatThrownBy(() -> port.validateEmailChange("", "de"))
        .isInstanceOfSatisfying(
            PersonValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new PersonFieldError("email", "REQUIRED"),
                        new PersonFieldError("language", "INVALID_LANGUAGE")));

    when(accounts.existsByPersonId(PERSON_ID)).thenReturn(true);
    assertThat(port.hasLinkedAccount(PERSON_ID)).isTrue();

    when(requestUseCase.request(PERSON_ID, "nouvelle.adresse@example.test", "ar", "subject-admin"))
        .thenReturn(
            Optional.of(new PendingEmailChange("nouvelle.adresse@example.test", expiresAt)));
    assertThat(
            port.requestDeferredEmailChange(
                PERSON_ID,
                new ValidatedEmailChange("nouvelle.adresse@example.test", "ar"),
                "subject-admin"))
        .contains(new PendingEmailChangeView("nouvelle.adresse@example.test", expiresAt));

    when(requestUseCase.request(PERSON_ID, "prise@example.test", "fr", "subject-admin"))
        .thenThrow(new PersonEmailAlreadyExistsException());
    assertThatThrownBy(() ->
            port.requestDeferredEmailChange(
                PERSON_ID, new ValidatedEmailChange("prise@example.test", "fr"), "subject-admin"))
        .isInstanceOf(DuplicatePersonEmailException.class);

    when(requestUseCase.request(PERSON_ID, "anonyme@example.test", "fr", "subject-admin"))
        .thenThrow(new PersonProfileAnonymizedException());
    assertThatThrownBy(() ->
            port.requestDeferredEmailChange(
                PERSON_ID, new ValidatedEmailChange("anonyme@example.test", "fr"), "subject-admin"))
        .isInstanceOf(PersonAnonymizedException.class);

    when(requestUseCase.request(PERSON_ID, "absente@example.test", "fr", "subject-admin"))
        .thenThrow(new fr.unify.identity.application.PersonNotFoundException(PERSON_ID));
    assertThatThrownBy(() ->
            port.requestDeferredEmailChange(
                PERSON_ID, new ValidatedEmailChange("absente@example.test", "fr"), "subject-admin"))
        .isInstanceOf(PersonNotFoundException.class);

    when(requestUseCase.request(PERSON_ID, "indisponible@example.test", "fr", "subject-admin"))
        .thenThrow(new IdentityProviderException("indisponible"));
    assertThatThrownBy(() ->
            port.requestDeferredEmailChange(
                PERSON_ID,
                new ValidatedEmailChange("indisponible@example.test", "fr"),
                "subject-admin"))
        .isInstanceOf(PersonIdentityProviderUnavailableException.class);

    port.cancelPendingEmailChange(PERSON_ID, "subject-admin");
    verify(cancelUseCase).cancel(PERSON_ID, "subject-admin");

    when(availability.isTakenOutsidePerson("libre@example.test", PERSON_ID)).thenReturn(false);
    assertThat(port.isEmailTakenOutside(PERSON_ID, "libre@example.test")).isFalse();
    when(availability.isTakenOutsidePerson("indisponible@example.test", PERSON_ID))
        .thenThrow(new IdentityProviderException("indisponible"));
    assertThatThrownBy(() -> port.isEmailTakenOutside(PERSON_ID, "indisponible@example.test"))
        .isInstanceOf(PersonIdentityProviderUnavailableException.class);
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
