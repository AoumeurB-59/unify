package fr.unify.person.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonValidationException;
import fr.unify.shared.application.AccessDeniedException;
import fr.unify.shared.application.AuthorizationPort;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequestPersonEmailChangeUseCaseTest {

  private static final LocalDate BIRTH_DATE = LocalDate.of(1990, 5, 12);
  private static final UUID MISSING_ID = UUID.fromString("00000000-0000-0000-0000-000000000901");
  private static final Instant EXPIRES_AT = Instant.parse("2026-12-27T10:00:00Z");

  private final FakePersonRepository repository = new FakePersonRepository();
  private final FakePersonEmailAdministrationPort administration =
      new FakePersonEmailAdministrationPort();
  private final List<UUID> auditedPersons = new ArrayList<>();
  private final List<String> auditedActors = new ArrayList<>();
  private final List<String> auditedFields = new ArrayList<>();
  private final List<UUID> cleanedPendingEmailChanges = new ArrayList<>();
  private AuthorizationPort authorization = permission -> {};
  private final RequestPersonEmailChangeUseCase useCase = createUseCase();

  private RequestPersonEmailChangeUseCase createUseCase() {
    return new RequestPersonEmailChangeUseCase(
        repository,
        permission -> authorization.require(permission),
        () -> Optional.of("subject-admin"),
        (actor, personId, changedFields) -> {
          auditedActors.add(actor);
          auditedPersons.add(personId);
          auditedFields.addAll(changedFields);
        },
        administration,
        cleanedPendingEmailChanges::add);
  }

  private Person existingPerson(String email) {
    Person person = Person.create("Dupont", "Marie", BIRTH_DATE, email, "0612345678");
    repository.add(person);
    return person;
  }

  @Test
  void updatesEmailDirectlyForPersonWithoutAccountAndAuditsEmailField() {
    Person person = existingPerson("marie.ancienne@example.test");

    PersonEmailChangeResult result =
        useCase.request(
            person.id(), new RequestPersonEmailChange("  Nouvelle.Adresse@Example.TEST ", "fr"));

    assertThat(result).isInstanceOf(PersonEmailChangeResult.Direct.class);
    PersonEmailChangeResult.Direct direct = (PersonEmailChangeResult.Direct) result;
    assertThat(direct.person().email()).isEqualTo("nouvelle.adresse@example.test");
    assertThat(direct.person().phone()).isEqualTo("0612345678");
    assertThat(repository.findById(person.id()).orElseThrow().email())
        .isEqualTo("nouvelle.adresse@example.test");
    assertThat(repository.savedEmails()).containsExactly("nouvelle.adresse@example.test");
    assertThat(auditedPersons).containsExactly(person.id());
    assertThat(auditedActors).containsExactly("subject-admin");
    assertThat(auditedFields).containsExactly("email");
    assertThat(cleanedPendingEmailChanges).containsExactly(person.id());
    assertThat(administration.deferredRequests()).isEmpty();
  }

  @Test
  void treatsSameEmailForPersonWithoutAccountAsNoWriteNoAudit() {
    Person person = existingPerson("marie@example.test");

    PersonEmailChangeResult result =
        useCase.request(person.id(), new RequestPersonEmailChange(" MARIE@Example.TEST ", null));

    assertThat(result).isInstanceOf(PersonEmailChangeResult.Direct.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditedPersons).isEmpty();
  }

  @Test
  void delegatesDeferredFlowWhenPersonHasLinkedAccount() {
    Person person = existingPerson("marie@example.test");
    administration.linkAccount(person.id());
    administration.deferredResult(
        Optional.of(
            new PendingEmailChangeView(
                "nouvelle@example.test", Instant.parse("2026-12-27T10:00:00Z"))));

    PersonEmailChangeResult result =
        useCase.request(person.id(), new RequestPersonEmailChange("nouvelle@example.test", "ar"));

    assertThat(result)
        .isEqualTo(
            new PersonEmailChangeResult.Pending(
                new PendingEmailChangeView("nouvelle@example.test", EXPIRES_AT)));
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditedPersons).isEmpty();
    assertThat(cleanedPendingEmailChanges).isEmpty();
    assertThat(administration.deferredRequests())
        .containsExactly(
            new FakePersonEmailAdministrationPort.DeferredRequest(
                person.id(), "nouvelle@example.test", "ar", "subject-admin"));
  }

  @Test
  void returnsNoChangeForDeferredFlowWhenAddressIsUnchanged() {
    Person person = existingPerson("marie@example.test");
    administration.linkAccount(person.id());
    administration.deferredResult(Optional.empty());

    PersonEmailChangeResult result =
        useCase.request(person.id(), new RequestPersonEmailChange("marie@example.test", null));

    assertThat(result).isEqualTo(new PersonEmailChangeResult.NoChange());
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditedPersons).isEmpty();
  }

  @Test
  void refusesDuplicateEmailBeforeWritingOrAuditing() {
    Person person = existingPerson("marie@example.test");
    repository.addExistingEmail("prise@example.test");

    assertThatThrownBy(() ->
            useCase.request(person.id(), new RequestPersonEmailChange("prise@example.test", null)))
        .isInstanceOf(DuplicatePersonEmailException.class);
    assertThat(repository.findById(person.id()).orElseThrow().email())
        .isEqualTo("marie@example.test");
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditedPersons).isEmpty();
  }

  @Test
  void refusesEmailTargetedOutsidePersonWithoutWriting() {
    Person person = existingPerson("marie@example.test");
    administration.takenOutside("prise@example.test");

    assertThatThrownBy(() ->
            useCase.request(person.id(), new RequestPersonEmailChange("prise@example.test", null)))
        .isInstanceOf(DuplicatePersonEmailException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditedPersons).isEmpty();
  }

  @Test
  void refusesUnknownAnonymizedAndUnauthorizedOperations() {
    assertThatThrownBy(() ->
            useCase.request(
                MISSING_ID, new RequestPersonEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(PersonNotFoundException.class);

    Person anonymized = existingPerson("anonyme@example.test").anonymize();
    repository.add(anonymized);
    assertThatThrownBy(() ->
            useCase.request(
                anonymized.id(), new RequestPersonEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(PersonAnonymizedException.class);

    authorization =
        permission -> {
          throw new AccessDeniedException("Permission refusée");
        };
    RequestPersonEmailChangeUseCase denied = createUseCase();
    assertThatThrownBy(() ->
            denied.request(
                anonymized.id(), new RequestPersonEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(repository.savedEmails()).isEmpty();
  }

  @Test
  void propagatesValidationAndProviderErrorsWithoutWriting() {
    Person person = existingPerson("marie@example.test");

    assertThatThrownBy(
            () -> useCase.request(person.id(), new RequestPersonEmailChange("pas-un-email", "de")))
        .isInstanceOfSatisfying(
            PersonValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .containsExactly(
                        new PersonFieldError("email", PersonFieldError.INVALID_EMAIL),
                        new PersonFieldError("language", "INVALID_LANGUAGE")));

    administration.failProvider(true);
    assertThatThrownBy(() ->
            useCase.request(
                person.id(), new RequestPersonEmailChange("nouvelle@example.test", null)))
        .isInstanceOf(PersonIdentityProviderUnavailableException.class);
    assertThat(repository.savedEmails()).isEmpty();
    assertThat(auditedPersons).isEmpty();
  }
}
