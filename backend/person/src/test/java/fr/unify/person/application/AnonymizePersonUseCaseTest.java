package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.domain.Permission;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnonymizePersonUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000110");
  private static final UUID MISSING_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000111");
  private static final String ADMIN_SUBJECT = "subject-admin";

  private final FakePersonRepository repository = new FakePersonRepository();
  private final List<Permission> requiredPermissions = new ArrayList<>();
  private final List<AuditCall> auditCalls = new ArrayList<>();
  private final List<LinkedAccountCall> linkedAccountCalls = new ArrayList<>();
  private final List<UUID> cleanedEmailChanges = new ArrayList<>();
  private final AnonymizePersonUseCase useCase =
      new AnonymizePersonUseCase(
          repository,
          requiredPermissions::add,
          () -> Optional.of(ADMIN_SUBJECT),
          (personId, email, name) ->
              linkedAccountCalls.add(new LinkedAccountCall(personId, email, name)),
          cleanedEmailChanges::add,
          (actor, personId) -> auditCalls.add(new AuditCall(actor, personId)));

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
  void anonymizesPersonIrreversiblyAndAuditsTheAction() {
    Person original = existingPerson();

    Person anonymized = useCase.anonymize(original.id());

    assertThat(requiredPermissions).containsExactly(PersonPermissions.DELETE);
    assertThat(anonymized.id()).isEqualTo(original.id());
    assertThat(anonymized.lastName()).isNotBlank().isNotEqualTo("Dupont");
    assertThat(anonymized.firstName()).isNotBlank().isNotEqualTo("Marie");
    assertThat(anonymized.birthDate()).isNotEqualTo(LocalDate.of(1990, 5, 12));
    assertThat(anonymized.email())
        .isNotEqualTo("marie.dupont@example.test")
        .matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    assertThat(anonymized.phone()).isNull();
    Person stored = repository.findById(original.id()).orElseThrow();
    assertThat(stored.lastName()).isEqualTo(anonymized.lastName());
    assertThat(stored.email()).isEqualTo(anonymized.email());
    assertThat(repository.savedEmails()).containsExactly(anonymized.email());
    assertThat(linkedAccountCalls)
        .containsExactly(
            new LinkedAccountCall(original.id(), anonymized.email(), anonymized.firstName()));
    assertThat(cleanedEmailChanges).containsExactly(original.id());
    assertThat(auditCalls).containsExactly(new AuditCall(ADMIN_SUBJECT, original.id()));
  }

  @Test
  void refusesWhenPermissionIsDeniedWithoutChangingOrAuditingPerson() {
    Person original = existingPerson();
    AuthorizationPort denying =
        permission -> {
          throw new AccessDeniedException("refus");
        };
    AnonymizePersonUseCase denied =
        new AnonymizePersonUseCase(
            repository,
            denying,
            () -> Optional.of(ADMIN_SUBJECT),
            (personId, email, name) ->
                linkedAccountCalls.add(new LinkedAccountCall(personId, email, name)),
            cleanedEmailChanges::add,
            (actor, personId) -> auditCalls.add(new AuditCall(actor, personId)));

    assertThatThrownBy(() -> denied.anonymize(original.id()))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(repository.findById(original.id()))
        .get()
        .extracting(Person::lastName)
        .isEqualTo("Dupont");
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(linkedAccountCalls).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void refusesWhenPersonDoesNotExist() {
    assertThatThrownBy(() -> useCase.anonymize(MISSING_PERSON_ID))
        .isInstanceOf(PersonNotFoundException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(linkedAccountCalls).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void refusesWhenNoActorIsAuthenticatedBeforeSavingOrAuditing() {
    Person original = existingPerson();
    AnonymizePersonUseCase anonymous =
        new AnonymizePersonUseCase(
            repository,
            permission -> {},
            Optional::empty,
            (personId, email, name) ->
                linkedAccountCalls.add(new LinkedAccountCall(personId, email, name)),
            cleanedEmailChanges::add,
            (actor, personId) -> auditCalls.add(new AuditCall(actor, personId)));

    assertThatThrownBy(() -> anonymous.anonymize(original.id()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(linkedAccountCalls).isEmpty();
    assertThat(auditCalls).isEmpty();
  }

  @Test
  void leavesPersonUnchangedWhenLinkedAccountCannotBeAnonymized() {
    Person original = existingPerson();
    List<LinkedAccountCall> attempted = new ArrayList<>();
    AnonymizePersonUseCase unavailable =
        new AnonymizePersonUseCase(
            repository,
            permission -> {},
            () -> Optional.of(ADMIN_SUBJECT),
            (personId, email, name) -> {
              attempted.add(new LinkedAccountCall(personId, email, name));
              throw new IllegalStateException("Keycloak indisponible");
            },
            cleanedEmailChanges::add,
            (actor, personId) -> auditCalls.add(new AuditCall(actor, personId)));

    assertThatThrownBy(() -> unavailable.anonymize(original.id()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(attempted).hasSize(1);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(repository.findById(original.id()).orElseThrow().lastName()).isEqualTo("Dupont");
    assertThat(auditCalls).isEmpty();
  }

  record AuditCall(String actor, UUID personId) {}

  record LinkedAccountCall(UUID personId, String email, String name) {}
}
