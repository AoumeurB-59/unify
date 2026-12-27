package fr.unify.app;

import fr.unify.identity.application.AuditEvent;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.CancelAdministrativeEmailChangeUseCase;
import fr.unify.identity.application.CurrentSubjectPort;
import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.IdentityProviderException;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.IdentityProviderUser;
import fr.unify.identity.application.InvalidPersonDraftException;
import fr.unify.identity.application.PendingEmailChangeLookup;
import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonDraft;
import fr.unify.identity.application.PersonEmailAlreadyExistsException;
import fr.unify.identity.application.PersonEmailAvailabilityUseCase;
import fr.unify.identity.application.PersonEmailDirectoryPort;
import fr.unify.identity.application.PersonEmailInfo;
import fr.unify.identity.application.PersonEmailUpdatePort;
import fr.unify.identity.application.PersonProfileAnonymizedException;
import fr.unify.identity.application.PersonProfileFieldError;
import fr.unify.identity.application.PersonProfileUpdate;
import fr.unify.identity.application.PersonProfileUpdatePort;
import fr.unify.identity.application.PersonProfileUpdateResult;
import fr.unify.identity.application.PersonProfileValidationException;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.PersonPseudonymizer;
import fr.unify.identity.application.PersonSearchMatcher;
import fr.unify.identity.application.PersonSearchPort;
import fr.unify.identity.application.PersonSummary;
import fr.unify.identity.application.PseudonymPersonDirectoryPort;
import fr.unify.identity.application.RequestAdministrativeEmailChangeUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.EmailChangeRequestValidationException;
import fr.unify.identity.domain.EmailChangeTarget;
import fr.unify.person.application.ChangePersonEmailUseCase;
import fr.unify.person.application.CurrentActorPort;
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
import fr.unify.person.application.PersonUpdateAuditPort;
import fr.unify.person.application.UpdatePerson;
import fr.unify.person.application.UpdatePersonDetailsUseCase;
import fr.unify.person.application.ValidatedEmailChange;
import fr.unify.person.domain.Person;
import fr.unify.person.domain.PersonAnonymizedException;
import fr.unify.person.domain.PersonFieldError;
import fr.unify.person.domain.PersonUpdate;
import fr.unify.person.domain.PersonValidationException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
  PersonEmailDirectoryPort personEmailDirectoryPort(PersonRepository persons) {
    return new PersonEmailDirectoryPort() {
      @Override
      public java.util.Optional<PersonEmailInfo> findByPersonId(UUID personId) {
        return persons
            .findById(personId)
            .map(person -> new PersonEmailInfo(person.email(), person.anonymized()));
      }

      @Override
      public boolean existsByEmailOtherThan(String email, UUID personId) {
        return persons
            .findByEmail(email)
            .filter(person -> !person.id().equals(personId))
            .isPresent();
      }
    };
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
  PersonProfileUpdatePort personProfileUpdatePort(UpdatePersonDetailsUseCase updatePersonDetails) {
    return (personId, update) -> updatePerson(personId, update, updatePersonDetails);
  }

  @Bean
  PersonEmailUpdatePort personEmailUpdatePort(ChangePersonEmailUseCase changePersonEmail) {
    return (personId, email) -> {
      try {
        changePersonEmail.changeEmail(personId, email);
      } catch (PersonAnonymizedException exception) {
        throw new PersonProfileAnonymizedException();
      } catch (DuplicatePersonEmailException exception) {
        throw new PersonEmailAlreadyExistsException();
      } catch (PersonNotFoundException exception) {
        throw new IllegalStateException(
            "Personne introuvable pour la confirmation de changement d'e-mail : " + personId,
            exception);
      } catch (PersonValidationException exception) {
        throw new IllegalStateException(
            "Adresse e-mail normalisée invalide lors de la confirmation : " + personId, exception);
      }
    };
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
  PersonUpdateAuditPort personUpdateAuditPort(AuditLogRecorder auditLog) {
    return (actor, personId, changedFields) ->
        auditLog.record(
            new AuditEvent(
                actor,
                AuditEventType.PERSON_UPDATED,
                personId,
                Map.of("fields", String.join(",", changedFields))));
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

  @Bean
  LinkedEmailChangeCleanupPort linkedEmailChangeCleanupPort(
      EmailChangeRequestRepository emailChanges) {
    return emailChanges::deleteByPersonId;
  }

  @Bean
  PersonPendingEmailPort personPendingEmailPort(PendingEmailChangeLookup lookup) {
    return personId ->
        lookup
            .find(personId)
            .map(pending ->
                new PendingEmailChangeView(
                    pending.pendingEmail(), pending.pendingEmailExpiresAt()));
  }

  @Bean
  PersonEmailAdministrationPort personEmailAdministrationPort(
      UserAccountRepository accounts,
      RequestAdministrativeEmailChangeUseCase requestEmailChange,
      CancelAdministrativeEmailChangeUseCase cancelEmailChange,
      PersonEmailAvailabilityUseCase emailAvailability) {
    return new PersonEmailAdministrationPort() {
      @Override
      public ValidatedEmailChange validateEmailChange(String email, String language) {
        try {
          EmailChangeTarget target = EmailChangeRequest.validateTarget(email, language);
          return new ValidatedEmailChange(target.email(), target.language().code());
        } catch (EmailChangeRequestValidationException exception) {
          List<PersonFieldError> errors =
              exception.errors().stream()
                  .map(error -> new PersonFieldError(error.field(), error.code()))
                  .toList();
          throw new PersonValidationException(errors);
        }
      }

      @Override
      public boolean hasLinkedAccount(UUID personId) {
        return accounts.existsByPersonId(personId);
      }

      @Override
      public java.util.Optional<PendingEmailChangeView> requestDeferredEmailChange(
          UUID personId, ValidatedEmailChange validated, String actor) {
        try {
          return requestEmailChange
              .request(personId, validated.email(), validated.language(), actor)
              .map(pending ->
                  new PendingEmailChangeView(
                      pending.pendingEmail(), pending.pendingEmailExpiresAt()));
        } catch (PersonEmailAlreadyExistsException exception) {
          throw new DuplicatePersonEmailException(validated.email());
        } catch (PersonProfileAnonymizedException exception) {
          throw new PersonAnonymizedException(personId);
        } catch (fr.unify.identity.application.PersonNotFoundException exception) {
          throw new PersonNotFoundException(personId);
        } catch (IdentityProviderException exception) {
          throw new PersonIdentityProviderUnavailableException();
        }
      }

      @Override
      public void cancelPendingEmailChange(UUID personId, String actor) {
        cancelEmailChange.cancel(personId, actor);
      }

      @Override
      public boolean isEmailTakenOutside(UUID personId, String email) {
        try {
          return emailAvailability.isTakenOutsidePerson(email, personId);
        } catch (IdentityProviderException exception) {
          throw new PersonIdentityProviderUnavailableException();
        }
      }
    };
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

  private static PersonProfileUpdateResult updatePerson(
      UUID personId, PersonProfileUpdate update, UpdatePersonDetailsUseCase updatePersonDetails) {
    try {
      PersonUpdate result =
          updatePersonDetails.update(
              personId,
              new UpdatePerson(
                  update.lastName(), update.firstName(), update.birthDate(), update.phone()));
      return new PersonProfileUpdateResult(summary(result.person()), result.changedFields());
    } catch (PersonValidationException exception) {
      List<PersonProfileFieldError> errors =
          exception.errors().stream()
              .map(error -> new PersonProfileFieldError(error.field(), error.code()))
              .toList();
      throw new PersonProfileValidationException(errors);
    } catch (PersonAnonymizedException exception) {
      throw new PersonProfileAnonymizedException();
    } catch (PersonNotFoundException exception) {
      throw new IllegalStateException(
          "Personne introuvable pour le Compte utilisateur : " + personId, exception);
    }
  }

  private static PersonSummary summary(Person person) {
    return new PersonSummary(
        person.id(),
        person.lastName(),
        person.firstName(),
        person.birthDate(),
        person.email(),
        person.phone());
  }
}
