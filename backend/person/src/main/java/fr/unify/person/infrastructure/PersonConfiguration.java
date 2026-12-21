package fr.unify.person.infrastructure;

import fr.unify.person.application.CreatePersonUseCase;
import fr.unify.person.application.GetPersonUseCase;
import fr.unify.person.application.ListPersonsUseCase;
import fr.unify.person.application.PersonRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PersonConfiguration {

  @Bean
  CreatePersonUseCase createPersonUseCase(PersonRepository repository) {
    return new CreatePersonUseCase(repository);
  }

  @Bean
  GetPersonUseCase getPersonUseCase(PersonRepository repository) {
    return new GetPersonUseCase(repository);
  }

  @Bean
  ListPersonsUseCase listPersonsUseCase(PersonRepository repository) {
    return new ListPersonsUseCase(repository);
  }
}
