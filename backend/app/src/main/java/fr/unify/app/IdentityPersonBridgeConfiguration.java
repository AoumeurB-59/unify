package fr.unify.app;

import fr.unify.identity.application.InvalidPersonDraftException;
import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.PersonSummary;
import fr.unify.person.application.FindOrCreatePersonUseCase;
import fr.unify.person.application.NewPerson;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonValidationException;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composition root du monolithe modulaire : relie les ports identité de résolution et de
 * provisionnement d'une Personne au contexte Personne sans créer de dépendance directe entre les
 * deux contextes (ADR 0035).
 */
@Configuration(proxyBeanMethods = false)
class IdentityPersonBridgeConfiguration {

  @Bean
  PersonDirectoryPort personDirectoryPort(PersonRepository persons) {
    return personId -> persons.findById(personId).map(IdentityPersonBridgeConfiguration::summary);
  }

  @Bean
  PersonProvisioningPort personProvisioningPort(FindOrCreatePersonUseCase findOrCreatePerson) {
    return draft -> findOrCreate(findOrCreatePerson, draft);
  }

  private static PersonSummary findOrCreate(
      FindOrCreatePersonUseCase findOrCreatePerson, PersonDraft draft) {
    try {
      return summary(
          findOrCreatePerson.findOrCreate(
              new NewPerson(
                  draft.lastName(),
                  draft.firstName(),
                  draft.birthDate(),
                  draft.email(),
                  draft.phone())));
    } catch (PersonValidationException exception) {
      List<InvalidPersonDraftException.Violation> violations =
          exception.errors().stream()
              .map(error -> new InvalidPersonDraftException.Violation(error.field(), error.code()))
              .toList();
      throw new InvalidPersonDraftException(violations);
    }
  }

  private static PersonSummary summary(Person person) {
    return new PersonSummary(
        person.id(), person.lastName(), person.firstName(), person.birthDate(), person.email());
  }
}
