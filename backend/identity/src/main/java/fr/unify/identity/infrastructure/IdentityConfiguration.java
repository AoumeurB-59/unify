package fr.unify.identity.infrastructure;

import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.CreateUserAccountUseCase;
import fr.unify.identity.application.CurrentSubjectPort;
import fr.unify.identity.application.GetMyProfileUseCase;
import fr.unify.identity.application.IdentityAuthorizationService;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.PermissionMatrixRepository;
import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.shared.application.AuthorizationPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class IdentityConfiguration {

  @Bean
  AuthorizationPort authorizationPort(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PermissionMatrixRepository permissions) {
    return new IdentityAuthorizationService(currentSubject, accounts, permissions);
  }

  @Bean
  GetMyProfileUseCase getMyProfileUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory) {
    return new GetMyProfileUseCase(currentSubject, accounts, personDirectory);
  }

  @Bean
  CreateUserAccountUseCase createUserAccountUseCase(
      UserAccountRepository accounts, AuthorizationPort authorization) {
    return new CreateUserAccountUseCase(accounts, authorization);
  }

  @Bean
  BootstrapFirstAdministratorUseCase bootstrapFirstAdministratorUseCase(
      UserAccountRepository accounts,
      PersonProvisioningPort persons,
      IdentityProviderPort identityProvider) {
    return new BootstrapFirstAdministratorUseCase(accounts, persons, identityProvider);
  }
}
