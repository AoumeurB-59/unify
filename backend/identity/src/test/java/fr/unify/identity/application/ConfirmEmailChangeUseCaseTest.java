package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import fr.unify.identity.domain.AccountStatus;
import fr.unify.identity.domain.AuditEventType;
import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeLanguage;
import fr.unify.identity.domain.EmailChangeRequest;
import fr.unify.identity.domain.EmailChangeRequestFieldError;
import fr.unify.identity.domain.EmailChangeRequestValidationException;
import fr.unify.identity.domain.EmailChangeToken;
import fr.unify.identity.domain.InvitationStatus;
import fr.unify.identity.domain.Profile;
import fr.unify.identity.domain.UserAccount;
import fr.unify.shared.application.SessionRevocationPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfirmEmailChangeUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000811");
  private static final UUID OTHER_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000812");
  private static final UUID REQUEST_ID = UUID.fromString("00000000-0000-0000-0000-000000000813");
  private static final UUID OTHER_REQUEST_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000814");
  private static final String ACCOUNT_SUBJECT = "subject-marie";
  private static final String REQUESTED_BY = "subject-demandeur-origine";
  private static final String CURRENT_EMAIL = "marie.actuelle@example.test";
  private static final String NEW_EMAIL = "nouvelle.adresse@example.test";
  private static final String TOKEN = "jeton-de-confirmation-opaque";
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  private final FakeUserAccountRepository accounts = new FakeUserAccountRepository();
  private final FakePersonEmailDirectoryPort personEmails = new FakePersonEmailDirectoryPort();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final FakeEmailChangeRequestRepository requests = new FakeEmailChangeRequestRepository();
  private final FakeAuditLogRecorder auditLog = new FakeAuditLogRecorder();
  private final List<PersonEmailUpdate> personEmailUpdates = new ArrayList<>();
  private final List<String> revokedSessions = new ArrayList<>();
  private final PersonEmailUpdatePort personEmailUpdatePort =
      (personId, email) -> personEmailUpdates.add(new PersonEmailUpdate(personId, email));
  private final SessionRevocationPort sessionRevocations = revokedSessions::add;
  private final ConfirmEmailChangeUseCase useCase =
      new ConfirmEmailChangeUseCase(
          requests,
          accounts,
          personEmails,
          personEmailUpdatePort,
          identityProvider,
          sessionRevocations,
          auditLog,
          Clock.fixed(NOW, ZoneOffset.UTC));

  @BeforeEach
  void setUp() {
    accounts.add(UserAccount.create(PERSON_ID, ACCOUNT_SUBJECT, Set.of(Profile.INTERVENANT)));
    personEmails.put(PERSON_ID, CURRENT_EMAIL);
    requests.add(
        request(
            REQUEST_ID, PERSON_ID, NEW_EMAIL, REQUESTED_BY, TOKEN, NOW.plus(Duration.ofHours(23))));
  }

  private static EmailChangeRequest request(
      UUID id,
      UUID personId,
      String newEmail,
      String requestedBy,
      String token,
      Instant expiresAt) {
    return EmailChangeRequest.reconstitute(
        id,
        personId,
        newEmail,
        EmailChangeLanguage.FR,
        requestedBy,
        EmailChangeChannel.SELF_SERVICE,
        EmailChangeToken.hash(token),
        expiresAt.minus(Duration.ofHours(24)),
        expiresAt);
  }

  @Test
  void confirmsPendingInvitationAccountSynchronizesKeycloakRevokesAndAuditsOriginalRequester() {
    useCase.confirm(TOKEN);

    assertThat(personEmailUpdates).containsExactly(new PersonEmailUpdate(PERSON_ID, NEW_EMAIL));
    assertThat(requests.findByPersonId(PERSON_ID)).isEmpty();
    assertThat(identityProvider.updatedLoginEmails())
        .containsExactly(new FakeIdentityProvider.UpdatedLoginEmail(ACCOUNT_SUBJECT, NEW_EMAIL));
    assertThat(identityProvider.activationSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(identityProvider.revokedSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(revokedSessions).containsExactly(ACCOUNT_SUBJECT);
    assertThat(auditLog.events())
        .singleElement()
        .satisfies(event -> {
          assertThat(event.actor()).isEqualTo(REQUESTED_BY);
          assertThat(event.eventType()).isEqualTo(AuditEventType.PERSON_UPDATED);
          assertThat(event.personId()).isEqualTo(PERSON_ID);
          assertThat(event.details()).containsExactly(Map.entry("fields", "email"));
        });
  }

  @Test
  void skipsActivationEmailWhenInvitationAlreadyAccepted() {
    accounts.add(acceptedAccount());

    useCase.confirm(TOKEN);

    assertThat(identityProvider.updatedLoginEmails())
        .containsExactly(new FakeIdentityProvider.UpdatedLoginEmail(ACCOUNT_SUBJECT, NEW_EMAIL));
    assertThat(identityProvider.activationSubjects()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).containsExactly(ACCOUNT_SUBJECT);
    assertThat(personEmailUpdates).hasSize(1);
  }

  @Test
  void confirmsDisabledAccountWithoutReactivatingItOrRequiringActiveStatus() {
    accounts.add(acceptedAccount().disable());

    useCase.confirm(TOKEN);

    assertThat(personEmailUpdates).containsExactly(new PersonEmailUpdate(PERSON_ID, NEW_EMAIL));
    assertThat(identityProvider.updatedLoginEmails())
        .containsExactly(new FakeIdentityProvider.UpdatedLoginEmail(ACCOUNT_SUBJECT, NEW_EMAIL));
    assertThat(identityProvider.revokedSubjects()).containsExactly(ACCOUNT_SUBJECT);
  }

  @Test
  void allowsKeycloakUserAlreadyHeldByTheSameAccount() {
    identityProvider.existingSubject(Optional.of(ACCOUNT_SUBJECT));

    useCase.confirm(TOKEN);

    assertThat(personEmailUpdates).hasSize(1);
    assertThat(auditLog.events()).hasSize(1);
  }

  @Test
  void rejectsUnknownTokenGenericallyWithoutEffectOrAudit() {
    assertThatThrownBy(() -> useCase.confirm("jeton-inconnu"))
        .isInstanceOf(InvalidEmailChangeTokenException.class);

    assertThat(personEmailUpdates).isEmpty();
    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(revokedSessions).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void rejectsExpiredTokenGenericallyAndPurgesExpiredRequest() {
    requests.add(
        request(REQUEST_ID, PERSON_ID, NEW_EMAIL, REQUESTED_BY, TOKEN, NOW.minusSeconds(1)));

    assertThatThrownBy(() -> useCase.confirm(TOKEN))
        .isInstanceOf(InvalidEmailChangeTokenException.class);

    assertThat(personEmailUpdates).isEmpty();
    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isEmpty();
  }

  @Test
  void rejectsMissingBlankAndTooLongTokensWithFieldErrors() {
    assertTokenValidation(null, EmailChangeRequestFieldError.REQUIRED);
    assertTokenValidation("   ", EmailChangeRequestFieldError.REQUIRED);
    assertTokenValidation(
        "a".repeat(EmailChangeToken.MAX_LENGTH + 1), EmailChangeRequestFieldError.TOO_LONG);

    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(personEmailUpdates).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  private void assertTokenValidation(String token, String expectedCode) {
    assertThatThrownBy(() -> useCase.confirm(token))
        .isInstanceOfSatisfying(
            EmailChangeRequestValidationException.class,
            exception ->
                assertThat(exception.errors())
                    .extracting(
                        EmailChangeRequestFieldError::field, EmailChangeRequestFieldError::code)
                    .containsExactly(tuple("token", expectedCode)));
  }

  @Test
  void refusesAnonymizedPersonWithoutKeycloakCallOrWrite() {
    personEmails.putAnonymized(PERSON_ID, CURRENT_EMAIL);

    assertThatThrownBy(() -> useCase.confirm(TOKEN))
        .isInstanceOf(PersonProfileAnonymizedException.class);

    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(personEmailUpdates).isEmpty();
    assertThat(revokedSessions).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void refusesAddressNowHeldByAnotherPersonWithoutCallingKeycloak() {
    personEmails.put(OTHER_PERSON_ID, NEW_EMAIL);

    assertThatThrownBy(() -> useCase.confirm(TOKEN))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(personEmailUpdates).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void refusesAddressHeldByForeignKeycloakUserWithoutWrite() {
    identityProvider.existingSubject(Optional.of("subject-etranger"));

    assertThatThrownBy(() -> useCase.confirm(TOKEN))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(personEmailUpdates).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void refusesAddressTargetedByAnotherPendingRequestWithoutWrite() {
    requests.addIgnoringEmailUniqueness(
        request(
            OTHER_REQUEST_ID,
            OTHER_PERSON_ID,
            NEW_EMAIL,
            "subject-autre",
            "autre-jeton",
            NOW.plus(Duration.ofHours(23))));

    assertThatThrownBy(() -> useCase.confirm(TOKEN))
        .isInstanceOf(PersonEmailAlreadyExistsException.class);

    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(identityProvider.revokedSubjects()).isEmpty();
    assertThat(personEmailUpdates).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void leavesDatabaseUntouchedAndTokenUsableWhenKeycloakIsUnavailable() {
    identityProvider.failKeycloak(true);

    assertThatThrownBy(() -> useCase.confirm(TOKEN)).isInstanceOf(IdentityProviderException.class);

    assertThat(personEmailUpdates).isEmpty();
    assertThat(revokedSessions).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();

    identityProvider.failKeycloak(false);
    useCase.confirm(TOKEN);

    assertThat(personEmailUpdates).hasSize(1);
    assertThat(requests.findByPersonId(PERSON_ID)).isEmpty();
    assertThat(auditLog.events()).hasSize(1);
  }

  @Test
  void leavesDatabaseUntouchedWhenActivationResendFailsAfterKeycloakCalls() {
    identityProvider.failActivation(true);

    assertThatThrownBy(() -> useCase.confirm(TOKEN)).isInstanceOf(IdentityProviderException.class);

    assertThat(personEmailUpdates).isEmpty();
    assertThat(revokedSessions).isEmpty();
    assertThat(auditLog.events()).isEmpty();
    assertThat(requests.findByPersonId(PERSON_ID)).isPresent();
  }

  @Test
  void refusesConfirmationWhenAccountIsMissingForThePerson() {
    accounts.delete(accounts.findByPersonId(PERSON_ID).orElseThrow());

    assertThatThrownBy(() -> useCase.confirm(TOKEN)).isInstanceOf(AccountNotFoundException.class);

    assertThat(identityProvider.updatedLoginEmails()).isEmpty();
    assertThat(personEmailUpdates).isEmpty();
    assertThat(auditLog.events()).isEmpty();
  }

  private UserAccount acceptedAccount() {
    UserAccount account = accounts.findByPersonId(PERSON_ID).orElseThrow();
    assertThat(account.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(account.invitationStatus()).isEqualTo(InvitationStatus.PENDING);
    return account.acceptInvitation();
  }

  private record PersonEmailUpdate(UUID personId, String email) {}
}
