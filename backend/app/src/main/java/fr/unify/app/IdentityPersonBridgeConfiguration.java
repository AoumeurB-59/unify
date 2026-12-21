package fr.unify.app;

import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonSummary;
import fr.unify.person.application.PersonRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composition root du monolithe modulaire : relie le port identité de résolution d'une Personne au
 * contexte Personne sans créer de dépendance directe entre les deux contextes (ADR 0035).
 */
@Configuration(proxyBeanMethods = false)
class IdentityPersonBridgeConfiguration {

  @Bean
  PersonDirectoryPort personDirectoryPort(PersonRepository persons) {
    return personId ->
        persons
            .findById(personId)
            .map(person ->
                new PersonSummary(
                    person.id(),
                    person.lastName(),
                    person.firstName(),
                    person.birthDate(),
                    person.email()));
  }
}
