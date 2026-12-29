package fr.unify.identity.infrastructure;

import fr.unify.identity.application.AcceptPendingInvitationUseCase;
import fr.unify.identity.application.AssignProfileUseCase;
import fr.unify.identity.application.AuditLogRecorder;
import fr.unify.identity.application.AuditLogRepository;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.CancelAdministrativeEmailChangeUseCase;
import fr.unify.identity.application.CancelEmailChangeUseCase;
import fr.unify.identity.application.ConfirmEmailChangeUseCase;
import fr.unify.identity.application.CorrelationIdPort;
import fr.unify.identity.application.CreateProfileUseCase;
import fr.unify.identity.application.CreateUserAccountUseCase;
import fr.unify.identity.application.CurrentSubjectPort;
import fr.unify.identity.application.DeactivateAccountUseCase;
import fr.unify.identity.application.DeleteDesignSystemFontUseCase;
import fr.unify.identity.application.DeleteDesignSystemThemeUseCase;
import fr.unify.identity.application.DeleteProfileUseCase;
import fr.unify.identity.application.DeleteUserAccountUseCase;
import fr.unify.identity.application.DesignSystemFontRepository;
import fr.unify.identity.application.DesignSystemThemeImportParser;
import fr.unify.identity.application.DesignSystemThemeRepository;
import fr.unify.identity.application.EmailChangeRequestRepository;
import fr.unify.identity.application.GetDesignSystemFontFileUseCase;
import fr.unify.identity.application.GetMyProfileUseCase;
import fr.unify.identity.application.GetPermissionMatrixUseCase;
import fr.unify.identity.application.GetProfileUseCase;
import fr.unify.identity.application.GetUserAccountUseCase;
import fr.unify.identity.application.IdentityAuthorizationService;
import fr.unify.identity.application.IdentityProviderPort;
import fr.unify.identity.application.ImportDesignSystemFontUseCase;
import fr.unify.identity.application.ImportDesignSystemThemeUseCase;
import fr.unify.identity.application.InviteUserAccountUseCase;
import fr.unify.identity.application.ListAuditEntriesUseCase;
import fr.unify.identity.application.ListDesignSystemFontsUseCase;
import fr.unify.identity.application.ListDesignSystemThemesUseCase;
import fr.unify.identity.application.ListMyLoginHistoryUseCase;
import fr.unify.identity.application.ListPermissionMatrixChangesUseCase;
import fr.unify.identity.application.ListProfilesUseCase;
import fr.unify.identity.application.LoadDemoDataUseCase;
import fr.unify.identity.application.PendingEmailChangeLookup;
import fr.unify.identity.application.PermissionCatalogPort;
import fr.unify.identity.application.PermissionMatrixChangeRepository;
import fr.unify.identity.application.PermissionMatrixRepository;
import fr.unify.identity.application.PersonDirectoryPort;
import fr.unify.identity.application.PersonEmailAvailabilityUseCase;
import fr.unify.identity.application.PersonEmailDirectoryPort;
import fr.unify.identity.application.PersonEmailUpdatePort;
import fr.unify.identity.application.PersonProfileUpdatePort;
import fr.unify.identity.application.PersonProvisioningPort;
import fr.unify.identity.application.PersonPseudonymizer;
import fr.unify.identity.application.PersonSearchPort;
import fr.unify.identity.application.ProfileRepository;
import fr.unify.identity.application.PseudonymPersonDirectoryPort;
import fr.unify.identity.application.ReactivateAccountUseCase;
import fr.unify.identity.application.RecordAuditEntryUseCase;
import fr.unify.identity.application.RecordAuthenticationEventUseCase;
import fr.unify.identity.application.RemoveProfileUseCase;
import fr.unify.identity.application.RequestAdministrativeEmailChangeUseCase;
import fr.unify.identity.application.RequestEmailChangeUseCase;
import fr.unify.identity.application.ResendInvitationUseCase;
import fr.unify.identity.application.RevokeAccountSessionsUseCase;
import fr.unify.identity.application.SetDefaultDesignSystemThemeUseCase;
import fr.unify.identity.application.UpdateMyPersonUseCase;
import fr.unify.identity.application.UpdatePermissionMatrixUseCase;
import fr.unify.identity.application.UpdateProfileUseCase;
import fr.unify.identity.application.UserAccountRepository;
import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.infrastructure.audit.AuditProperties;
import fr.unify.identity.infrastructure.audit.HmacPersonPseudonymizer;
import fr.unify.identity.infrastructure.audit.TraceContextCorrelationIdAdapter;
import fr.unify.shared.application.AuthorizationPort;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.application.SessionRevocationPort;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AuditProperties.class)
public class IdentityConfiguration {

  @Bean
  PersonPseudonymizer personPseudonymizer(AuditProperties properties) {
    return new HmacPersonPseudonymizer(properties.pseudonymKey());
  }

  @Bean
  CorrelationIdPort correlationIdPort() {
    return new TraceContextCorrelationIdAdapter();
  }

  @Bean
  Clock auditClock() {
    return Clock.systemUTC();
  }

  @Bean
  RecordAuditEntryUseCase auditLogRecorder(
      AuditLogRepository repository,
      PersonPseudonymizer pseudonymizer,
      CorrelationIdPort correlationIdPort,
      Clock auditClock) {
    return new RecordAuditEntryUseCase(repository, pseudonymizer, correlationIdPort, auditClock);
  }

  @Bean
  VerifyAuditChainUseCase verifyAuditChainUseCase(AuditLogRepository repository) {
    return new VerifyAuditChainUseCase(repository);
  }

  @Bean
  ListAuditEntriesUseCase listAuditEntriesUseCase(
      AuditLogRepository repository,
      AuthorizationPort authorization,
      PersonPseudonymizer pseudonymizer,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory,
      PseudonymPersonDirectoryPort pseudonymPersonDirectory,
      PersonSearchPort personSearch) {
    return new ListAuditEntriesUseCase(
        repository,
        authorization,
        pseudonymizer,
        accounts,
        personDirectory,
        pseudonymPersonDirectory,
        personSearch);
  }

  @Bean
  RecordAuthenticationEventUseCase recordAuthenticationEventUseCase(
      UserAccountRepository accounts, AuditLogRecorder auditLog) {
    return new RecordAuthenticationEventUseCase(accounts, auditLog);
  }

  @Bean
  ListMyLoginHistoryUseCase listMyLoginHistoryUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonPseudonymizer pseudonymizer,
      AuditLogRepository repository,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation) {
    return new ListMyLoginHistoryUseCase(
        currentSubject, accounts, pseudonymizer, repository, auditLog, acceptPendingInvitation);
  }

  @Bean
  AcceptPendingInvitationUseCase acceptPendingInvitationUseCase(
      UserAccountRepository accounts, AuditLogRecorder auditLog) {
    return new AcceptPendingInvitationUseCase(accounts, auditLog);
  }

  @Bean
  AuthorizationPort authorizationPort(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PermissionMatrixRepository permissions,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation) {
    return new IdentityAuthorizationService(
        currentSubject, accounts, permissions, auditLog, acceptPendingInvitation);
  }

  @Bean
  PendingEmailChangeLookup pendingEmailChangeLookup(
      EmailChangeRequestRepository requests, Clock auditClock) {
    return new PendingEmailChangeLookup(requests, auditClock);
  }

  @Bean
  GetMyProfileUseCase getMyProfileUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PermissionMatrixRepository permissions,
      PersonDirectoryPort personDirectory,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation,
      PendingEmailChangeLookup pendingEmailChanges) {
    return new GetMyProfileUseCase(
        currentSubject,
        accounts,
        profiles,
        permissions,
        personDirectory,
        auditLog,
        acceptPendingInvitation,
        pendingEmailChanges);
  }

  @Bean
  UpdateMyPersonUseCase updateMyPersonUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PermissionMatrixRepository permissions,
      PersonProfileUpdatePort personUpdater,
      AuditLogRecorder auditLog,
      AcceptPendingInvitationUseCase acceptPendingInvitation,
      PendingEmailChangeLookup pendingEmailChanges) {
    return new UpdateMyPersonUseCase(
        currentSubject,
        accounts,
        profiles,
        permissions,
        personUpdater,
        auditLog,
        acceptPendingInvitation,
        pendingEmailChanges);
  }

  @Bean
  RequestEmailChangeUseCase requestEmailChangeUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonEmailDirectoryPort personEmails,
      IdentityProviderPort identityProvider,
      EmailChangeRequestRepository requests,
      AuditLogRecorder auditLog,
      DomainEventPublisher events,
      Clock auditClock) {
    return new RequestEmailChangeUseCase(
        currentSubject,
        accounts,
        personEmails,
        identityProvider,
        requests,
        auditLog,
        events,
        auditClock);
  }

  @Bean
  CancelEmailChangeUseCase cancelEmailChangeUseCase(
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      EmailChangeRequestRepository requests,
      AuditLogRecorder auditLog,
      Clock auditClock) {
    return new CancelEmailChangeUseCase(currentSubject, accounts, requests, auditLog, auditClock);
  }

  @Bean
  RequestAdministrativeEmailChangeUseCase requestAdministrativeEmailChangeUseCase(
      UserAccountRepository accounts,
      PersonEmailDirectoryPort personEmails,
      IdentityProviderPort identityProvider,
      EmailChangeRequestRepository requests,
      AuditLogRecorder auditLog,
      DomainEventPublisher events,
      Clock auditClock) {
    return new RequestAdministrativeEmailChangeUseCase(
        accounts, personEmails, identityProvider, requests, auditLog, events, auditClock);
  }

  @Bean
  CancelAdministrativeEmailChangeUseCase cancelAdministrativeEmailChangeUseCase(
      EmailChangeRequestRepository requests, AuditLogRecorder auditLog, Clock auditClock) {
    return new CancelAdministrativeEmailChangeUseCase(requests, auditLog, auditClock);
  }

  @Bean
  PersonEmailAvailabilityUseCase personEmailAvailabilityUseCase(
      EmailChangeRequestRepository requests,
      IdentityProviderPort identityProvider,
      Clock auditClock) {
    return new PersonEmailAvailabilityUseCase(requests, identityProvider, auditClock);
  }

  @Bean
  ConfirmEmailChangeUseCase confirmEmailChangeUseCase(
      EmailChangeRequestRepository requests,
      UserAccountRepository accounts,
      PersonEmailDirectoryPort personEmails,
      PersonEmailUpdatePort personEmailUpdates,
      IdentityProviderPort identityProvider,
      SessionRevocationPort sessionRevocations,
      AuditLogRecorder auditLog,
      Clock auditClock) {
    return new ConfirmEmailChangeUseCase(
        requests,
        accounts,
        personEmails,
        personEmailUpdates,
        identityProvider,
        sessionRevocations,
        auditLog,
        auditClock);
  }

  @Bean
  CreateUserAccountUseCase createUserAccountUseCase(
      UserAccountRepository accounts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new CreateUserAccountUseCase(accounts, authorization, currentSubject, auditLog);
  }

  @Bean
  AssignProfileUseCase assignProfileUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new AssignProfileUseCase(
        accounts, profiles, identityProvider, authorization, currentSubject, auditLog);
  }

  @Bean
  RemoveProfileUseCase removeProfileUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new RemoveProfileUseCase(accounts, profiles, authorization, currentSubject, auditLog);
  }

  @Bean
  DeactivateAccountUseCase deactivateAccountUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new DeactivateAccountUseCase(
        accounts, identityProvider, authorization, currentSubject, auditLog);
  }

  @Bean
  DeleteUserAccountUseCase deleteUserAccountUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      EmailChangeRequestRepository emailChanges,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new DeleteUserAccountUseCase(
        accounts, identityProvider, emailChanges, authorization, currentSubject, auditLog);
  }

  @Bean
  ReactivateAccountUseCase reactivateAccountUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new ReactivateAccountUseCase(
        accounts, identityProvider, authorization, currentSubject, auditLog);
  }

  @Bean
  RevokeAccountSessionsUseCase revokeAccountSessionsUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog,
      SessionRevocationPort sessionRevocations) {
    return new RevokeAccountSessionsUseCase(
        accounts, identityProvider, authorization, currentSubject, auditLog, sessionRevocations);
  }

  @Bean
  InviteUserAccountUseCase inviteUserAccountUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PersonDirectoryPort personDirectory,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new InviteUserAccountUseCase(
        accounts,
        profiles,
        personDirectory,
        identityProvider,
        authorization,
        currentSubject,
        auditLog);
  }

  @Bean
  ResendInvitationUseCase resendInvitationUseCase(
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new ResendInvitationUseCase(
        accounts, identityProvider, authorization, currentSubject, auditLog);
  }

  @Bean
  GetUserAccountUseCase getUserAccountUseCase(
      UserAccountRepository accounts, AuthorizationPort authorization) {
    return new GetUserAccountUseCase(accounts, authorization);
  }

  @Bean
  LoadDemoDataUseCase loadDemoDataUseCase(
      UserAccountRepository accounts,
      ProfileRepository profiles,
      PersonProvisioningPort persons,
      IdentityProviderPort identityProvider,
      AuditLogRecorder auditLog) {
    return new LoadDemoDataUseCase(accounts, profiles, persons, identityProvider, auditLog);
  }

  @Bean
  BootstrapFirstAdministratorUseCase bootstrapFirstAdministratorUseCase(
      UserAccountRepository accounts,
      PersonProvisioningPort persons,
      IdentityProviderPort identityProvider,
      AuditLogRecorder auditLog) {
    return new BootstrapFirstAdministratorUseCase(accounts, persons, identityProvider, auditLog);
  }

  @Bean
  GetPermissionMatrixUseCase getPermissionMatrixUseCase(
      PermissionMatrixRepository matrix,
      ProfileRepository profiles,
      PermissionCatalogPort catalog,
      AuthorizationPort authorization) {
    return new GetPermissionMatrixUseCase(matrix, profiles, catalog, authorization);
  }

  @Bean
  UpdatePermissionMatrixUseCase updatePermissionMatrixUseCase(
      PermissionMatrixRepository matrix,
      PermissionMatrixChangeRepository changes,
      ProfileRepository profiles,
      PermissionCatalogPort catalog,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      PersonPseudonymizer pseudonymizer,
      AuditLogRecorder auditLog,
      Clock auditClock) {
    return new UpdatePermissionMatrixUseCase(
        matrix,
        changes,
        profiles,
        catalog,
        authorization,
        currentSubject,
        accounts,
        pseudonymizer,
        auditLog,
        auditClock);
  }

  @Bean
  ListProfilesUseCase listProfilesUseCase(
      ProfileRepository profiles, UserAccountRepository accounts, AuthorizationPort authorization) {
    return new ListProfilesUseCase(profiles, accounts, authorization);
  }

  @Bean
  GetProfileUseCase getProfileUseCase(
      ProfileRepository profiles, UserAccountRepository accounts, AuthorizationPort authorization) {
    return new GetProfileUseCase(profiles, accounts, authorization);
  }

  @Bean
  CreateProfileUseCase createProfileUseCase(
      ProfileRepository profiles,
      UserAccountRepository accounts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog,
      Clock auditClock) {
    return new CreateProfileUseCase(
        profiles, accounts, authorization, currentSubject, auditLog, auditClock);
  }

  @Bean
  UpdateProfileUseCase updateProfileUseCase(
      ProfileRepository profiles,
      UserAccountRepository accounts,
      IdentityProviderPort identityProvider,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new UpdateProfileUseCase(
        profiles, accounts, identityProvider, authorization, currentSubject, auditLog);
  }

  @Bean
  DeleteProfileUseCase deleteProfileUseCase(
      ProfileRepository profiles,
      UserAccountRepository accounts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      AuditLogRecorder auditLog) {
    return new DeleteProfileUseCase(profiles, accounts, authorization, currentSubject, auditLog);
  }

  @Bean
  ListPermissionMatrixChangesUseCase listPermissionMatrixChangesUseCase(
      PermissionMatrixChangeRepository repository,
      AuthorizationPort authorization,
      UserAccountRepository accounts,
      PersonDirectoryPort personDirectory) {
    return new ListPermissionMatrixChangesUseCase(
        repository, authorization, accounts, personDirectory);
  }

  @Bean
  ListDesignSystemThemesUseCase listDesignSystemThemesUseCase(
      DesignSystemThemeRepository themes, AuthorizationPort authorization) {
    return new ListDesignSystemThemesUseCase(themes, authorization);
  }

  @Bean
  ImportDesignSystemThemeUseCase importDesignSystemThemeUseCase(
      DesignSystemThemeRepository themes,
      DesignSystemThemeImportParser parser,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    return new ImportDesignSystemThemeUseCase(
        themes, parser, authorization, currentSubject, accounts, auditLog);
  }

  @Bean
  SetDefaultDesignSystemThemeUseCase setDefaultDesignSystemThemeUseCase(
      DesignSystemThemeRepository themes,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    return new SetDefaultDesignSystemThemeUseCase(
        themes, authorization, currentSubject, accounts, auditLog);
  }

  @Bean
  DeleteDesignSystemThemeUseCase deleteDesignSystemThemeUseCase(
      DesignSystemThemeRepository themes,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    return new DeleteDesignSystemThemeUseCase(
        themes, authorization, currentSubject, accounts, auditLog);
  }

  @Bean
  ListDesignSystemFontsUseCase listDesignSystemFontsUseCase(
      DesignSystemFontRepository fonts, AuthorizationPort authorization) {
    return new ListDesignSystemFontsUseCase(fonts, authorization);
  }

  @Bean
  ImportDesignSystemFontUseCase importDesignSystemFontUseCase(
      DesignSystemFontRepository fonts,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    return new ImportDesignSystemFontUseCase(
        fonts, authorization, currentSubject, accounts, auditLog);
  }

  @Bean
  DeleteDesignSystemFontUseCase deleteDesignSystemFontUseCase(
      DesignSystemFontRepository fonts,
      DesignSystemThemeRepository themes,
      AuthorizationPort authorization,
      CurrentSubjectPort currentSubject,
      UserAccountRepository accounts,
      AuditLogRecorder auditLog) {
    return new DeleteDesignSystemFontUseCase(
        fonts, themes, authorization, currentSubject, accounts, auditLog);
  }

  @Bean
  GetDesignSystemFontFileUseCase getDesignSystemFontFileUseCase(DesignSystemFontRepository fonts) {
    return new GetDesignSystemFontFileUseCase(fonts);
  }
}
