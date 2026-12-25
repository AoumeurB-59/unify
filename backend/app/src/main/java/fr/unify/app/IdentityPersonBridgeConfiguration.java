package fr.unify.app;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.CurrentSubjectPort;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.InvalidPersonDraftException;
import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.PersonPseudonymizer;
import fr.unify.identity.application.PersonSearchMatcher;
import fr.unify.identity.application.PersonSearchPort;
import fr.unify.identity.application.PersonSummary;
import fr.unify.identity.application.PseudonymPersonDirectoryPort;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.person.application.CurrentActorPort;
import fr.unify.person.application.FindOrCreatePersonUseCase;
import fr.unify.person.application.LinkedAccountAnonymizationPort;
import fr.unify.person.application.NewPerson;
import fr.unify.person.application.PersonAuditPort;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonValidationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composition root du monolithe modulaire : relie les ports des contextes identité et Personne dans
 * les deux sens (résolution et provisionnement d'une Personne, acteur courant et traçage d'audit,
 * anonymisation d'un éventuel Compte utilisateur rattaché) sans créer de dépendance directe entre
 * les deux contextes (ADR 0035).
 */
@Configuration(proxyBeanMethods = false)
class IdentityPersonBridgeConfiguration {

  @Bean
  PersonDirectoryPort personDirectoryPort(PersonRepository persons) {
    return personId -> persons.findById(personId).map(IdentityPersonBridgeConfiguration::summary);
  }

  @Bean
  PersonSearchPort personSearchPort(PersonRepository persons) {
    return query ->
        persons.findAll().stream()
            .map(IdentityPersonBridgeConfiguration::summary)
            .filter(person -> PersonSearchMatcher.matches(person, query))
            .toList();
  }

  @Bean
  PseudonymPersonDirectoryPort pseudonymPersonDirectoryPort(
      PersonRepository persons, PersonPseudonymizer pseudonymizer) {
    return pseudonyms -> {
      if (pseudonyms.isEmpty()) {
        return Map.of();
      }
      Set<String> wanted = Set.copyOf(pseudonyms);
      Map<String, PersonSummary> found = new HashMap<>();
      for (Person person : persons.findAll()) {
        String pseudonym = pseudonymizer.pseudonymize(person.id());
        if (wanted.contains(pseudonym)) {
          found.put(pseudonym, summary(person));
        }
      }
      return Map.copyOf(found);
    };
  }

  @Bean
  PersonProvisioningPort personProvisioningPort(FindOrCreatePersonUseCase findOrCreatePerson) {
    return draft -> findOrCreate(findOrCreatePerson, draft);
  }

  @Bean
  CurrentActorPort personCurrentActorPort(CurrentSubjectPort currentSubject) {
    return currentSubject::currentSubject;
  }

  @Bean
  PersonAuditPort personAuditPort(AuditLogRecorder auditLog) {
    return (actor, personId) ->
        auditLog.record(
            new AuditEvent(actor, AuditEventType.PERSON_ANONYMIZED, personId, Map.of()));
  }

  @Bean
  LinkedAccountAnonymizationPort linkedAccountAnonymizationPort(
      UserAccountRepository accounts, IdentityProviderPort identityProvider) {
    return (personId, anonymousEmail, anonymousName) ->
        accounts
            .findByPersonId(personId)
            .ifPresent(account ->
                identityProvider.anonymizeUser(
                    account.subject(),
                    new IdentityProviderUser(anonymousEmail, anonymousName, anonymousName)));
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
