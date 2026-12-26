package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.person.domain.PersonValidationException;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UpdatePersonUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000120");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000121");
  private static final String ADMIN_SUBJECT = "subject-admin";

  private final FakePersonRepository repository = new FakePersonRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final List<AuditCall> auditCalls = new ArrayList<>();
  private final UpdatePersonUseCase useCase =
      new UpdatePersonUseCase(
          repository,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          (actor, personId, changedFields) ->
              auditCalls.add(new AuditCall(actor, personId, changedFields)));

  private Person existingPerson() {
    Person person =
        Person.create(
            "Dupont",
            "Marie",
            LocalDate.of(1990, 5, 12),
            "marie.dupont@example.test",
            "0612345678");
    repository.add(person);
    return person;
  }

  @Test
  void requiresUpdatePermissionAndAuditsEffectiveChangeWithFieldNamesOnly() {
    Person original = existingPerson();

    PersonUpdate result =
        useCase.update(
            original.id(),
            new UpdatePerson(" Martin ", " Claire ", LocalDate.of(1990, 5, 12), null));

    assertThat(requiredPermissions).containsExactly(PersonPermissions.UPDATE);
    assertThat(result.changedFields()).containsExactly("lastName", "firstName", "phone");
    assertThat(result.person().id()).isEqualTo(original.id());
    assertThat(result.person().lastName()).isEqualTo("Martin");
    assertThat(result.person().firstName()).isEqualTo("Claire");
    assertThat(result.person().phone()).isNull();
    assertThat(result.person().birthDate()).isEqualTo(LocalDate.of(1990, 5, 12));
    assertThat(result.person().email()).isEqualTo("marie.dupont@example.test");
    assertThat(repository.savedEmails()).containsExactly("marie.dupont@example.test");
    assertThat(auditCalls)
        .containsExactly(
            new AuditCall(ADMIN_SUBJECT, original.id(), List.of("lastName", "firstName", "phone")));
  }

  @Test
  void doesNotSaveNorAuditWhenNothingChanges() {
    Person original = existingPerson();

    PersonUpdate result =
        useCase.update(
            original.id(),
            new UpdatePerson(" Dupont ", "Marie", LocalDate.of(1990, 5, 12), "0612345678"));

    assertThat(result.changedFields()).isEmpty();
    assertThat(result.person().lastName()).isEqualTo("Dupont");
    assertThat(result.person().firstName()).isEqualTo("Marie");
    assertThat(result.person().phone()).isEqualTo("0612345678");
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutReadingSavingOrAuditing() {
    Person original = existingPerson();
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    UpdatePersonUseCase denied =
        new UpdatePersonUseCase(
            repository,
            denying,
            () -> Optional.of(ADMIN_SUBJECT),
            (actor, personId, changedFields) ->
                auditCalls.add(new AuditCall(actor, personId, changedFields)));

    assertThatThrownBy(() ->
            denied.update(
                original.id(),
                new UpdatePerson("Martin", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void refusesUnknownPerson() {
    assertThatThrownBy(() ->
            useCase.update(
                MISSING_PERSON_ID,
                new UpdatePerson("Martin", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(PersonNotFoundException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void refusesAnonymizedPersonWithoutSavingOrAuditing() {
    Person anonymized = existingPerson().anonymize();
    repository.add(anonymized);

    assertThatThrownBy(() ->
            useCase.update(
                anonymized.id(),
                new UpdatePerson("Martin", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(PersonAnonymizedException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void propagatesValidationErrorsWithoutSavingOrAuditing() {
    Person original = existingPerson();

    assertThatThrownBy(() ->
            useCase.update(
                original.id(), new UpdatePerson(" ", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(PersonValidationException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void refusesEffectiveChangeWithoutAuthenticatedActorBeforeSavingOrAuditing() {
    Person original = existingPerson();
    UpdatePersonUseCase anonymous =
        new UpdatePersonUseCase(
            repository,
            permission -> {},
            Optional::empty,
            (actor, personId, changedFields) ->
                auditCalls.add(new AuditCall(actor, personId, changedFields)));

    assertThatThrownBy(() ->
            anonymous.update(
                original.id(),
                new UpdatePerson("Martin", "Claire", LocalDate.of(1990, 5, 12), null)))
        .isInstanceOf(IllegalStateException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void updatesBirthDateAndAuditsOnlyBirthDateField() {
    Person original = existingPerson();

    PersonUpdate result =
        useCase.update(
            original.id(),
            new UpdatePerson("Dupont", "Marie", LocalDate.of(1991, 6, 15), "0612345678"));

    assertThat(result.changedFields()).containsExactly("birthDate");
    assertThat(result.person().birthDate()).isEqualTo(LocalDate.of(1991, 6, 15));
    assertThat(result.person().email()).isEqualTo("marie.dupont@example.test");
    assertThat(auditCalls)
        .containsExactly(new AuditCall(ADMIN_SUBJECT, original.id(), List.of("birthDate")));
  }

  @Test
  void refusesMissingBirthDateWithoutSavingOrAuditing() {
    Person original = existingPerson();

    assertThatThrownBy(() ->
            useCase.update(original.id(), new UpdatePerson("Dupont", "Marie", null, "0612345678")))
        .isInstanceOf(PersonValidationException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  record AuditCall(String actor, UUID personId, List<String> changedFields) {}
}
