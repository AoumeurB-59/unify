package fr.unify.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.identity.domain.EmailChangeChannel;
import fr.unify.identity.domain.EmailChangeRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PersonEmailAvailabilityUseCaseTest {

  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000821");
  private static final UUID OTHER_PERSON_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000822");
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  private final FakeEmailChangeRequestRepository requests = new FakeEmailChangeRequestRepository();
  private final FakeIdentityProvider identityProvider = new FakeIdentityProvider();
  private final PersonEmailAvailabilityUseCase useCase =
      new PersonEmailAvailabilityUseCase(
          requests, identityProvider, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void detectsPendingRequestOfAnotherPerson() {
    requests.add(
        EmailChangeRequest.create(
            OTHER_PERSON_ID,
            "ciblee@example.test",
            null,
            "subject-autre",
            EmailChangeChannel.SELF_SERVICE,
            NOW));

    assertThat(useCase.isTakenOutsidePerson("ciblee@example.test", PERSON_ID)).isTrue();
    assertThat(useCase.isTakenOutsidePerson("ciblee@example.test", OTHER_PERSON_ID)).isFalse();
  }

  @Test
  void purgesExpiredRequestsBeforeCheckingAvailability() {
    requests.add(
        EmailChangeRequest.create(
            OTHER_PERSON_ID,
            "expiree@example.test",
            null,
            "subject-autre",
            EmailChangeChannel.SELF_SERVICE,
            NOW.minus(Duration.ofHours(25))));

    assertThat(useCase.isTakenOutsidePerson("expiree@example.test", PERSON_ID)).isFalse();
    assertThat(requests.deleteExpiredCalls()).isEqualTo(1);
    assertThat(requests.findByNewEmail("expiree@example.test")).isEmpty();
  }

  @Test
  void detectsKeycloakUserAndSurfacesProviderFailure() {
    identityProvider.existingSubject(Optional.of("subject-autre"));
    assertThat(useCase.isTakenOutsidePerson("keycloak@example.test", PERSON_ID)).isTrue();

    identityProvider.existingSubject(Optional.empty());
    assertThat(useCase.isTakenOutsidePerson("libre@example.test", PERSON_ID)).isFalse();

    identityProvider.failKeycloak(true);
    assertThatThrownBy(() -> useCase.isTakenOutsidePerson("libre@example.test", PERSON_ID))
        .isInstanceOf(IdentityProviderException.class);
  }
}
