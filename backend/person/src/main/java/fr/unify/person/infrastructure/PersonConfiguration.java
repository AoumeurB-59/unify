package fr.unify.person.infrastructure;

import fr.unify.person.application.AnonymizePersonUseCase;
import fr.unify.person.application.CancelPersonEmailChangeUseCase;
import fr.unify.person.application.ChangePersonEmailUseCase;
import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.CurrentActorPort;
import fr.unify.person.application.FindOrCreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.LinkedAccountAnonymizationPort;
import fr.unify.person.application.LinkedEmailChangeCleanupPort;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.application.PersonAuditPort;
import fr.unify.person.application.PersonEmailAdministrationPort;
import fr.unify.person.application.PersonRepository;
import fr.unify.person.application.PersonUpdateAuditPort;
import fr.unify.person.application.RequestPersonEmailChangeUseCase;
import fr.unify.person.application.UpdatePersonDetailsUseCase;
import fr.unify.person.application.UpdatePersonUseCase;
import fr.unify.shared.application.AuthorizationPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PersonConfiguration {

  @Bean
  CreatePersonUseCase createPersonUseCase(
      PersonRepository repository, AuthorizationPort authorization) {
    return new CreatePersonUseCase(repository, authorization);
  }

  @Bean
  AnonymizePersonUseCase anonymizePersonUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      LinkedAccountAnonymizationPort linkedAccounts,
      LinkedEmailChangeCleanupPort linkedEmailChanges,
      PersonAuditPort audit) {
    return new AnonymizePersonUseCase(
        repository, authorization, currentActor, linkedAccounts, linkedEmailChanges, audit);
  }

  @Bean
  FindOrCreatePersonUseCase findOrCreatePersonUseCase(PersonRepository repository) {
    return new FindOrCreatePersonUseCase(repository);
  }

  @Bean
  GetPersonUseCase getPersonUseCase(PersonRepository repository, AuthorizationPort authorization) {
    return new GetPersonUseCase(repository, authorization);
  }

  @Bean
  ListPersonsUseCase listPersonsUseCase(
      PersonRepository repository, AuthorizationPort authorization) {
    return new ListPersonsUseCase(repository, authorization);
  }

  @Bean
  UpdatePersonDetailsUseCase updatePersonDetailsUseCase(PersonRepository repository) {
    return new UpdatePersonDetailsUseCase(repository);
  }

  @Bean
  UpdatePersonUseCase updatePersonUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      PersonUpdateAuditPort audit) {
    return new UpdatePersonUseCase(repository, authorization, currentActor, audit);
  }

  @Bean
  ChangePersonEmailUseCase changePersonEmailUseCase(PersonRepository repository) {
    return new ChangePersonEmailUseCase(repository);
  }

  @Bean
  RequestPersonEmailChangeUseCase requestPersonEmailChangeUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      PersonUpdateAuditPort audit,
      PersonEmailAdministrationPort emailAdministration,
      LinkedEmailChangeCleanupPort pendingEmailChanges) {
    return new RequestPersonEmailChangeUseCase(
        repository, authorization, currentActor, audit, emailAdministration, pendingEmailChanges);
  }

  @Bean
  CancelPersonEmailChangeUseCase cancelPersonEmailChangeUseCase(
      PersonRepository repository,
      AuthorizationPort authorization,
      CurrentActorPort currentActor,
      PersonEmailAdministrationPort emailAdministration) {
    return new CancelPersonEmailChangeUseCase(
        repository, authorization, currentActor, emailAdministration);
  }
}
