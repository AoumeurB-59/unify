package fr.unify.worker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.shared.application.EmailChangeJobType;
import fr.unify.worker.domain.EmailChangeLanguage;
import fr.unify.worker.domain.EmailChangeRequest;
import fr.unify.worker.domain.EmailChangeToken;
import fr.unify.worker.domain.Job;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EmailChangeJobHandlersTest {

  private static final UUID REQUEST_ID = UUID.fromString("00000000-0000-0000-0000-000000000951");
  private static final UUID PERSON_ID = UUID.fromString("00000000-0000-0000-0000-000000000952");
  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final WorkerLog LOG =
      new WorkerLog() {
        @Override
        public void info(String message, Object... arguments) {}

        @Override
        public void warn(String message, Object... arguments) {}

        @Override
        public void error(String message, Object... arguments) {}
      };

  private final FakeRepository repository = new FakeRepository();
  private final FakeSender sender = new FakeSender();

  @Test
  void verificationGeneratesHashesAndSendsLinkWhenRequestIsPending() {
    repository.request =
        new EmailChangeRequest(
            REQUEST_ID,
            PERSON_ID,
            "nouvelle@example.test",
            EmailChangeLanguage.AR,
            NOW.plusSeconds(3600),
            null);
    EmailChangeVerificationJobHandler handler =
        new EmailChangeVerificationJobHandler(repository, sender, CLOCK, LOG);

    assertThat(handler.type()).isEqualTo(EmailChangeJobType.EMAIL_CHANGE_VERIFICATION.name());
    handler.handle(job(Map.of("requestId", REQUEST_ID.toString())));

    assertThat(repository.recordedHash).matches("^[0-9a-f]{64}$");
    assertThat(repository.recordedNow).isEqualTo(NOW);
    assertThat(repository.expiredDeleted).isEqualTo(1);
    assertThat(sender.verifications).hasSize(1);
    SentVerification sent = sender.verifications.get(0);
    assertThat(sent.recipient()).isEqualTo("nouvelle@example.test");
    assertThat(sent.language()).isEqualTo(EmailChangeLanguage.AR);
    assertThat(EmailChangeToken.hash(sent.token())).isEqualTo(repository.recordedHash);
  }

  @Test
  void verificationIgnoresMissingExpiredDeletedOrRecordedFalseRequests() {
    EmailChangeVerificationJobHandler handler =
        new EmailChangeVerificationJobHandler(repository, sender, CLOCK, LOG);
    Job job = job(Map.of("requestId", REQUEST_ID.toString()));

    repository.request = null;
    handler.handle(job);
    assertThat(sender.verifications).isEmpty();

    repository.request =
        new EmailChangeRequest(
            REQUEST_ID, PERSON_ID, "nouvelle@example.test", EmailChangeLanguage.FR, NOW, null);
    handler.handle(job);
    assertThat(sender.verifications).isEmpty();

    repository.request =
        new EmailChangeRequest(
            REQUEST_ID,
            PERSON_ID,
            "nouvelle@example.test",
            EmailChangeLanguage.FR,
            NOW.plusSeconds(60),
            null);
    repository.acceptRecord = false;
    handler.handle(job);
    assertThat(sender.verifications).isEmpty();
  }

  @Test
  void notificationSendsToPreviousAddressWithoutTokenAndIgnoresInvalidStates() {
    EmailChangeNotificationJobHandler handler =
        new EmailChangeNotificationJobHandler(repository, sender, CLOCK, LOG);
    Job job = job(Map.of("requestId", REQUEST_ID.toString()));

    repository.request =
        new EmailChangeRequest(
            REQUEST_ID,
            PERSON_ID,
            "nouvelle@example.test",
            EmailChangeLanguage.FR,
            NOW.plusSeconds(60),
            null);
    repository.personEmail = "ancienne@example.test";
    assertThat(handler.type()).isEqualTo(EmailChangeJobType.EMAIL_CHANGE_NOTIFICATION.name());
    handler.handle(job);
    assertThat(sender.notifications)
        .containsExactly(new SentNotification("ancienne@example.test", EmailChangeLanguage.FR));

    repository.personEmail = null;
    handler.handle(job);
    assertThat(sender.notifications).hasSize(1);

    repository.request = null;
    handler.handle(job);
    assertThat(sender.notifications).hasSize(1);

    repository.request =
        new EmailChangeRequest(
            REQUEST_ID,
            PERSON_ID,
            "nouvelle@example.test",
            EmailChangeLanguage.FR,
            NOW.minusSeconds(1),
            null);
    handler.handle(job);
    assertThat(sender.notifications).hasSize(1);
  }

  @Test
  void forwardsEnglishLanguageToVerificationAndNotificationSenders() {
    repository.request =
        new EmailChangeRequest(
            REQUEST_ID,
            PERSON_ID,
            "nouvelle.en@example.test",
            EmailChangeLanguage.EN,
            NOW.plusSeconds(3600),
            null);
    repository.personEmail = "ancienne.en@example.test";
    EmailChangeVerificationJobHandler verification =
        new EmailChangeVerificationJobHandler(repository, sender, CLOCK, LOG);
    EmailChangeNotificationJobHandler notification =
        new EmailChangeNotificationJobHandler(repository, sender, CLOCK, LOG);
    Job job = job(Map.of("requestId", REQUEST_ID.toString()));

    verification.handle(job);
    notification.handle(job);

    assertThat(sender.verifications)
        .singleElement()
        .satisfies(sent -> {
          assertThat(sent.recipient()).isEqualTo("nouvelle.en@example.test");
          assertThat(sent.language()).isEqualTo(EmailChangeLanguage.EN);
        });
    assertThat(sender.notifications)
        .containsExactly(new SentNotification("ancienne.en@example.test", EmailChangeLanguage.EN));
  }

  @Test
  void rejectsMissingOrMalformedRequestId() {
    EmailChangeVerificationJobHandler handler =
        new EmailChangeVerificationJobHandler(repository, sender, CLOCK, LOG);
    assertThatThrownBy(() -> handler.handle(job(Map.of())))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("absent");
    assertThatThrownBy(() -> handler.handle(job(Map.of("requestId", "pas-un-uuid"))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("invalide");
  }

  private static Job job(Map<String, String> payload) {
    return new Job(UUID.randomUUID(), "TYPE", "key", payload, 1, 3);
  }

  static final class FakeRepository implements EmailChangeRequestRepository {

    EmailChangeRequest request;
    String personEmail;
    boolean acceptRecord = true;
    String recordedHash;
    Instant recordedNow;
    int expiredDeleted;

    @Override
    public Optional<EmailChangeRequest> findById(UUID id) {
      return request == null ? Optional.empty() : Optional.of(request);
    }

    @Override
    public Optional<String> findPersonEmail(UUID personId) {
      return Optional.ofNullable(personEmail);
    }

    @Override
    public boolean recordTokenHash(UUID id, String tokenHash, Instant now) {
      recordedHash = tokenHash;
      recordedNow = now;
      return acceptRecord;
    }

    @Override
    public int deleteExpired(Instant now) {
      expiredDeleted++;
      if (request != null && request.isExpiredAt(now)) {
        request = null;
      }
      return 0;
    }
  }

  static final class FakeSender implements EmailChangeMailSender {

    final List<SentVerification> verifications = new ArrayList<>();
    final List<SentNotification> notifications = new ArrayList<>();

    @Override
    public void sendVerification(String recipient, EmailChangeLanguage language, String token) {
      verifications.add(new SentVerification(recipient, language, token));
    }

    @Override
    public void sendNotification(String recipient, EmailChangeLanguage language) {
      notifications.add(new SentNotification(recipient, language));
    }
  }

  record SentVerification(String recipient, EmailChangeLanguage language, String token) {}

  record SentNotification(String recipient, EmailChangeLanguage language) {}
}
