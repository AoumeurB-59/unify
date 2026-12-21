package fr.unify.app;

import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.PersonSummary;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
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
  PersonProvisioningPort personProvisioningPort(PersonRepository persons) {
    return draft -> findOrCreate(persons, draft);
  }

  private static PersonSummary findOrCreate(PersonRepository persons, PersonDraft draft) {
    Person candidate =
        Person.create(
            draft.lastName(), draft.firstName(), draft.birthDate(), draft.email(), draft.phone());
    return persons
        .findByEmail(candidate.email())
        .map(IdentityPersonBridgeConfiguration::summary)
        .orElseGet(() -> summary(persons.save(candidate)));
  }

  private static PersonSummary summary(Person person) {
    return new PersonSummary(
        person.id(), person.lastName(), person.firstName(), person.birthDate(), person.email());
  }
}
