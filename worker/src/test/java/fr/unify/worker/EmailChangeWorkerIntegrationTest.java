package fr.unify.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import fr.unify.shared.application.DomainEvent;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.application.EmailChangeJobs;
import fr.unify.shared.application.PeriodicJobType;
import fr.unify.worker.domain.EmailChangeToken;
import fr.unify.worker.infrastructure.jobs.ScheduledJobPoller;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Vérifie de bout en bout sur PostgreSQL réel et Mailpit l'envoi des e-mails du changement d'e-mail
 * par le worker (ADR 0040) : jeton aléatoire à usage unique dont seule l'empreinte SHA-256 est
 * stockée, e-mails localisés FR/AR RTL, notification à l'ancienne adresse sans lien, reprise après
 * échec SMTP avec remplacement du jeton, jobs ignorés si demande supprimée/remplacée/expirée et
 * purge des demandes expirées (ADR 0027, ADR 0038).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
      "unify.worker.scheduling.enabled=false",
      "unify.jobs.max-attempts=3",
      "unify.worker.jobs.retry-delay-seconds=1",
      "unify.worker.jobs.batch-size=10",
      "unify.worker.jobs.lock-duration-seconds=60",
      "unify.worker.periodic.interval-seconds=86400",
      "spring.mail.properties.mail.smtp.auth=false",
      "spring.mail.properties.mail.smtp.starttls.enable=false",
      "spring.mail.properties.mail.smtp.ssl.enable=false"
    })
@Import(EmailChangeWorkerIntegrationTest.TestInfrastructureConfiguration.class)
class EmailChangeWorkerIntegrationTest {

  private static final Instant NOW = Instant.parse("2030-01-15T12:00:00Z");
  private static final AdjustableClock CLOCK = new AdjustableClock(NOW);
  private static final FlakyJavaMailSender FLAKY_MAIL_SENDER = new FlakyJavaMailSender();
  private static final OtlpCaptureServer OTLP = SharedWorkerInfrastructure.OTLP;
  private static final PostgreSQLContainer<?> POSTGRES = SharedWorkerInfrastructure.POSTGRES;
  private static final GenericContainer<?> MAILPIT = SharedWorkerInfrastructure.MAILPIT;
  private static final JdbcTemplate OWNER_JDBC = SharedWorkerInfrastructure.OWNER_JDBC;
  private static final HttpClient HTTP = HttpClient.newHttpClient();
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern CONFIRMATION_TOKEN =
      Pattern.compile("/confirmer-email\\?token=([A-Za-z0-9_-]+)");

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> TestDatabase.APP_USER);
    registry.add("spring.datasource.password", () -> TestDatabase.APP_PASSWORD);
    registry.add("spring.mail.host", MAILPIT::getHost);
    registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
    registry.add("unify.email.from", () -> "no-reply@unify.test");
    registry.add("unify.email.from-name", () -> "Unify Test");
    registry.add("unify.email.web-base-url", () -> "http://web.example.test/");
    registry.add("management.opentelemetry.otlp.endpoint", OTLP::endpoint);
    registry.add("management.opentelemetry.tracing.export.schedule-delay", () -> "200ms");
    registry.add("management.opentelemetry.logging.export.schedule-delay", () -> "200ms");
    registry.add("management.otlp.metrics.export.step", () -> "1s");
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class TestInfrastructureConfiguration {

    @Bean
    @Primary
    Clock adjustableClock() {
      return CLOCK;
    }

    @Bean
    @Primary
    JavaMailSenderImpl flakyJavaMailSender(
        @org.springframework.beans.factory.annotation.Value("${spring.mail.host:localhost}")
            String host,
        @org.springframework.beans.factory.annotation.Value("${spring.mail.port:25}") int port) {
      FLAKY_MAIL_SENDER.setHost(host);
      FLAKY_MAIL_SENDER.setPort(port);
      FLAKY_MAIL_SENDER.setDefaultEncoding("UTF-8");
      return FLAKY_MAIL_SENDER;
    }
  }

  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private DomainEventPublisher domainEventPublisher;
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private ScheduledJobPoller scheduledJobPoller;

  @BeforeEach
  void setUp() throws Exception {
    CLOCK.set(NOW);
    FLAKY_MAIL_SENDER.failNext(0);
    OWNER_JDBC.execute(
        "truncate table email_change_requests, jobs, persons restart identity cascade");
    clearMailpit();
  }

  @Test
  void sendsFrenchVerificationEmailWithHashedSingleUseTokenAndNoEmailInJobs() throws Exception {
    UUID personId = insertPerson("ancienne@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle@example.test", "fr", NOW.plus(Duration.ofHours(24)));

    publish(EmailChangeJobs.verification(requestId));
    scheduledJobPoller.pollJobs();

    assertThat(jobByKey(requestId.toString()).get("status")).isEqualTo("SUCCEEDED");
    String storedHash =
        jdbcTemplate.queryForObject(
            "select token_hash from email_change_requests where id = ?", String.class, requestId);
    assertThat(storedHash).matches("^[0-9a-f]{64}$");

    ReceivedEmail email = waitForEmail("nouvelle@example.test");
    assertThat(email.subject()).isEqualTo("Vérifiez votre nouvelle adresse e-mail");
    assertThat(email.html())
        .contains("lang=\"fr\"")
        .contains("Confirmer mon adresse e-mail")
        .contains("http://web.example.test/confirmer-email?token=");
    String token = extractToken(email.html());
    assertThat(token).hasSizeGreaterThanOrEqualTo(43);
    assertThat(EmailChangeToken.hash(token)).isEqualTo(storedHash);
    assertThat(token).isNotIn(storedHash);

    String jobsDump =
        jdbcTemplate.queryForObject("select json_agg(payload)::text from jobs", String.class);
    String requestsDump =
        jdbcTemplate.queryForObject(
            "select coalesce(string_agg(row_to_json(requests)::text, ''), '')"
                + " from email_change_requests requests",
            String.class);
    assertThat(jobsDump)
        .contains(requestId.toString())
        .doesNotContain("nouvelle@example.test")
        .doesNotContain(token)
        .doesNotContain(storedHash);
    assertThat(requestsDump).doesNotContain(token).doesNotContain(storedHash + token);
    assertThat(jdbcTemplate.queryForList("select email from persons order by email", String.class))
        .containsExactly("ancienne@example.test");
  }

  @Test
  void sendsArabicRightToLeftVerificationEmail() throws Exception {
    UUID personId = insertPerson("ancienne@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle.ar@example.test", "ar", NOW.plus(Duration.ofHours(24)));

    publish(EmailChangeJobs.verification(requestId));
    scheduledJobPoller.pollJobs();

    ReceivedEmail email = waitForEmail("nouvelle.ar@example.test");
    assertThat(email.subject()).isEqualTo("تحقق من عنوان بريدك الإلكتروني الجديد");
    assertThat(email.html())
        .contains("lang=\"ar\"")
        .contains("dir=\"rtl\"")
        .contains("تأكيد عنوان بريدي الإلكتروني");
    String token = extractToken(email.html());
    String storedHash =
        jdbcTemplate.queryForObject(
            "select token_hash from email_change_requests where id = ?", String.class, requestId);
    assertThat(EmailChangeToken.hash(token)).isEqualTo(storedHash);
  }

  @Test
  void sendsEnglishVerificationEmailWithLinkAndNoFrenchOrArabicResidue() throws Exception {
    UUID personId = insertPerson("ancienne.en@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle.en@example.test", "en", NOW.plus(Duration.ofHours(24)));

    publish(EmailChangeJobs.verification(requestId));
    scheduledJobPoller.pollJobs();

    assertThat(jobByKey(requestId.toString()).get("status")).isEqualTo("SUCCEEDED");
    ReceivedEmail email = waitForEmail("nouvelle.en@example.test");
    assertThat(email.subject()).isEqualTo("Verify your new email address");
    assertThat(email.html())
        .contains("lang=\"en\"")
        .contains("dir=\"ltr\"")
        .contains("Confirm my email address")
        .contains("http://web.example.test/confirmer-email?token=")
        .doesNotContain("lang=\"fr\"")
        .doesNotContain("lang=\"ar\"")
        .doesNotContain("Bonjour")
        .doesNotContain("Vérifiez");
    assertThat(email.html()).matches("(?s)\\A[\\x00-\\x7F]*\\z");
    String token = extractToken(email.html());
    String storedHash =
        jdbcTemplate.queryForObject(
            "select token_hash from email_change_requests where id = ?", String.class, requestId);
    assertThat(EmailChangeToken.hash(token)).isEqualTo(storedHash);
  }

  @Test
  void sendsEnglishNotificationToPreviousAddressWithoutLinkOrToken() throws Exception {
    UUID personId = insertPerson("ancienne.en@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle.en@example.test", "en", NOW.plus(Duration.ofHours(24)));

    publish(EmailChangeJobs.notification(requestId));
    scheduledJobPoller.pollJobs();

    assertThat(jobByKey(requestId.toString()).get("status")).isEqualTo("SUCCEEDED");
    ReceivedEmail email = waitForEmail("ancienne.en@example.test");
    assertThat(email.subject()).isEqualTo("Email address change request");
    assertThat(email.html())
        .contains("lang=\"en\"")
        .contains("dir=\"ltr\"")
        .contains("A request to change the email address")
        .doesNotContain("/confirmer-email")
        .doesNotContain("token=")
        .doesNotContain("lang=\"fr\"")
        .doesNotContain("lang=\"ar\"")
        .doesNotContain("Bonjour")
        .doesNotContain("Demande")
        .doesNotContain("adresse");
    assertThat(email.html()).matches("(?s)\\A[\\x00-\\x7F]*\\z");
    assertThat(countEmails()).isEqualTo(1);
  }

  @Test
  void migratesLanguageConstraintToAcceptEnglishAndRejectUnknownValues() {
    Integer migration =
        OWNER_JDBC.queryForObject(
            "select count(*) from flyway_schema_history where version = '21' and success = true",
            Integer.class);
    assertThat(migration).isEqualTo(1);

    UUID englishPerson = insertPerson("personne.en@example.test");
    assertThat(
            insertRequest(
                englishPerson, "nouvelle.en@example.test", "en", NOW.plus(Duration.ofHours(24))))
        .isNotNull();

    UUID invalidPerson = insertPerson("personne.invalide@example.test");
    assertThatThrownBy(() ->
            insertRequest(
                invalidPerson, "nouvelle.de@example.test", "de", NOW.plus(Duration.ofHours(24))))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void sendsInformativeNotificationToPreviousAddressWithoutLinkOrToken() throws Exception {
    UUID personId = insertPerson("ancienne@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle@example.test", "fr", NOW.plus(Duration.ofHours(24)));

    publish(EmailChangeJobs.notification(requestId));
    scheduledJobPoller.pollJobs();

    assertThat(jobByKey(requestId.toString()).get("status")).isEqualTo("SUCCEEDED");
    ReceivedEmail email = waitForEmail("ancienne@example.test");
    assertThat(email.subject()).isEqualTo("Demande de changement d’adresse e-mail");
    assertThat(email.html())
        .contains("Une demande de changement")
        .doesNotContain("/confirmer-email")
        .doesNotContain("token=");
    assertThat(countEmails()).isEqualTo(1);
    assertThat(
            jdbcTemplate.queryForObject(
                "select token_hash from email_change_requests where id = ?",
                String.class,
                requestId))
        .isNull();
  }

  @Test
  void sendsArabicNotificationToPreviousAddressWithoutLinkOrToken() throws Exception {
    UUID personId = insertPerson("ancienne.ar@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle.ar@example.test", "ar", NOW.plus(Duration.ofHours(24)));

    publish(EmailChangeJobs.notification(requestId));
    scheduledJobPoller.pollJobs();

    assertThat(jobByKey(requestId.toString()).get("status")).isEqualTo("SUCCEEDED");
    ReceivedEmail email = waitForEmail("ancienne.ar@example.test");
    assertThat(email.subject()).isEqualTo("طلب تغيير عنوان البريد الإلكتروني");
    assertThat(email.html())
        .contains("lang=\"ar\"")
        .contains("dir=\"rtl\"")
        .doesNotContain("/confirmer-email")
        .doesNotContain("token=");
    assertThat(countEmails()).isEqualTo(1);
  }

  @Test
  void retriesVerificationAfterSmtpFailureAndReplacesToken() throws Exception {
    UUID personId = insertPerson("ancienne@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle@example.test", "fr", NOW.plus(Duration.ofHours(24)));
    FLAKY_MAIL_SENDER.failNext(1);

    publish(EmailChangeJobs.verification(requestId));
    scheduledJobPoller.pollJobs();

    Map<String, Object> firstAttempt = jobByKey(requestId.toString());
    assertThat(firstAttempt.get("status")).isEqualTo("PENDING");
    assertThat(firstAttempt.get("attempts")).isEqualTo(1);
    String firstHash =
        jdbcTemplate.queryForObject(
            "select token_hash from email_change_requests where id = ?", String.class, requestId);
    assertThat(firstHash).matches("^[0-9a-f]{64}$");
    assertThat(countEmails()).isZero();

    CLOCK.advance(Duration.ofSeconds(1));
    scheduledJobPoller.pollJobs();

    Map<String, Object> secondAttempt = jobByKey(requestId.toString());
    assertThat(secondAttempt.get("status")).isEqualTo("SUCCEEDED");
    assertThat(secondAttempt.get("attempts")).isEqualTo(2);
    String secondHash =
        jdbcTemplate.queryForObject(
            "select token_hash from email_change_requests where id = ?", String.class, requestId);
    assertThat(secondHash).matches("^[0-9a-f]{64}$").isNotEqualTo(firstHash);
    ReceivedEmail email = waitForEmail("nouvelle@example.test");
    String token = extractToken(email.html());
    assertThat(EmailChangeToken.hash(token)).isEqualTo(secondHash).isNotEqualTo(firstHash);
  }

  @Test
  void exhaustsRetriesWhenSmtpRemainsUnavailableAndKeepsJobBounded() {
    UUID personId = insertPerson("ancienne@example.test");
    UUID requestId =
        insertRequest(personId, "nouvelle@example.test", "fr", NOW.plus(Duration.ofHours(24)));
    FLAKY_MAIL_SENDER.failNext(10);

    publish(EmailChangeJobs.verification(requestId));
    for (int attempt = 0; attempt < 3; attempt++) {
      scheduledJobPoller.pollJobs();
      CLOCK.advance(Duration.ofSeconds(1));
    }
    scheduledJobPoller.pollJobs();

    Map<String, Object> job = jobByKey(requestId.toString());
    assertThat(job.get("status")).isEqualTo("FAILED");
    assertThat(job.get("attempts")).isEqualTo(3);
    assertThat(countEmails()).isZero();
  }

  @Test
  void ignoresJobsWhenRequestIsCancelledReplacedOrExpired() throws Exception {
    UUID personId = insertPerson("ancienne@example.test");
    UUID cancelledId =
        insertRequest(personId, "annulee@example.test", "fr", NOW.plus(Duration.ofHours(24)));
    publish(EmailChangeJobs.verification(cancelledId));
    publish(EmailChangeJobs.notification(cancelledId));
    jdbcTemplate.update("delete from email_change_requests where id = ?", cancelledId);
    scheduledJobPoller.pollJobs();
    assertThat(jobStatusesByKey(cancelledId.toString())).containsOnly("SUCCEEDED");
    assertThat(countEmails()).isZero();

    UUID replacedId =
        insertRequest(personId, "remplacee@example.test", "fr", NOW.plus(Duration.ofHours(24)));
    publish(EmailChangeJobs.verification(replacedId));
    publish(EmailChangeJobs.notification(replacedId));
    jdbcTemplate.update("delete from email_change_requests where id = ?", replacedId);
    UUID currentId =
        insertRequest(personId, "courante@example.test", "fr", NOW.plus(Duration.ofHours(24)));
    scheduledJobPoller.pollJobs();
    assertThat(jobStatusesByKey(replacedId.toString())).containsOnly("SUCCEEDED");
    assertThat(countEmails()).isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select token_hash from email_change_requests where id = ?",
                String.class,
                currentId))
        .isNull();

    jdbcTemplate.update("delete from email_change_requests where id = ?", currentId);
    UUID expiredId = insertRequest(personId, "expiree@example.test", "fr", NOW.minusSeconds(1));
    publish(EmailChangeJobs.verification(expiredId));
    scheduledJobPoller.pollJobs();
    assertThat(jobByKey(expiredId.toString()).get("status")).isEqualTo("SUCCEEDED");
    assertThat(countEmails()).isZero();
    assertThat(
            jdbcTemplate.queryForObject(
                "select count(*) from email_change_requests where id = ?",
                Integer.class,
                expiredId))
        .isZero();
  }

  @Test
  void periodicRetentionPurgeDeletesOnlyExpiredEmailChangeRequests() {
    UUID personId = insertPerson("ancienne@example.test");
    UUID expiredId = insertRequest(personId, "expiree@example.test", "fr", NOW.minusSeconds(1));
    UUID activePerson = insertPerson("autre.ancienne@example.test");
    UUID activeId =
        insertRequest(activePerson, "active@example.test", "ar", NOW.plus(Duration.ofHours(1)));

    publish(DomainEvent.of(PeriodicJobType.PURGE_RETENTION.name(), "purge-expired"));
    scheduledJobPoller.pollJobs();

    assertThat(jobByKey("purge-expired").get("status")).isEqualTo("SUCCEEDED");
    assertThat(jdbcTemplate.queryForList("select id from email_change_requests", UUID.class))
        .containsExactly(activeId)
        .doesNotContain(expiredId);
    assertThat(
            jdbcTemplate.queryForObject(
                "select token_hash from email_change_requests where id = ?",
                String.class,
                activeId))
        .isNull();
  }

  private UUID insertPerson(String email) {
    UUID id = UUID.randomUUID();
    jdbcTemplate.update(
        "insert into persons (id, last_name, first_name, birth_date, email) values (?, ?, ?, ?, ?)",
        id,
        "Dupont",
        "Marie",
        java.time.LocalDate.of(1990, 5, 12),
        email);
    return id;
  }

  private UUID insertRequest(UUID personId, String newEmail, String language, Instant expiresAt) {
    UUID id = UUID.randomUUID();
    jdbcTemplate.update(
        """
        insert into email_change_requests
          (id, person_id, new_email, language, requested_by, channel, created_at, expires_at)
        values (?, ?, ?, ?, ?, 'SELF_SERVICE', ?, ?)
        """,
        id,
        personId,
        newEmail,
        language,
        "subject-marie",
        OffsetDateTime.ofInstant(expiresAt.minus(Duration.ofHours(24)), ZoneOffset.UTC),
        OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
    return id;
  }

  private void publish(DomainEvent event) {
    new TransactionTemplate(transactionManager)
        .executeWithoutResult(status -> domainEventPublisher.publish(event));
  }

  private Map<String, Object> jobByKey(String key) {
    return jdbcTemplate.queryForMap(
        "select id, status, attempts, max_attempts, last_error, payload::text as payload"
            + " from jobs where idempotency_key = ? limit 1",
        key);
  }

  private List<String> jobStatusesByKey(String key) {
    return jdbcTemplate.queryForList(
        "select status from jobs where idempotency_key = ? order by type", String.class, key);
  }

  private static String extractToken(String html) {
    Matcher matcher = CONFIRMATION_TOKEN.matcher(html);
    assertThat(matcher.find()).as("lien de confirmation présent dans l'e-mail").isTrue();
    return matcher.group(1);
  }

  private void clearMailpit() throws Exception {
    HttpResponse<Void> response =
        HTTP.send(
            HttpRequest.newBuilder(URI.create(mailpitUrl() + "/api/v1/messages")).DELETE().build(),
            HttpResponse.BodyHandlers.discarding());
    assertThat(response.statusCode()).isEqualTo(200);
  }

  private int countEmails() {
    try {
      HttpResponse<String> response =
          HTTP.send(
              HttpRequest.newBuilder(URI.create(mailpitUrl() + "/api/v1/messages")).GET().build(),
              HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      JsonNode body = JSON.readTree(response.body());
      return body.path("total").asInt(body.path("messages").size());
    } catch (Exception exception) {
      throw new IllegalStateException(exception);
    }
  }

  private ReceivedEmail waitForEmail(String recipient) throws Exception {
    long deadline = System.currentTimeMillis() + 10_000;
    while (System.currentTimeMillis() < deadline) {
      ReceivedEmail found = findEmail(recipient);
      if (found != null) {
        return found;
      }
      Thread.sleep(100);
    }
    throw new AssertionError("Aucun e-mail reçu par " + recipient + " dans Mailpit");
  }

  private ReceivedEmail findEmail(String recipient) throws Exception {
    HttpResponse<String> response =
        HTTP.send(
            HttpRequest.newBuilder(URI.create(mailpitUrl() + "/api/v1/messages")).GET().build(),
            HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    JsonNode body = JSON.readTree(response.body());
    for (JsonNode message : body.path("messages")) {
      boolean addressedTo = false;
      for (JsonNode to : message.path("To")) {
        if (recipient.equalsIgnoreCase(to.path("Address").asString())) {
          addressedTo = true;
          break;
        }
      }
      if (!addressedTo) {
        continue;
      }
      String id = message.path("ID").asString();
      HttpResponse<String> detailResponse =
          HTTP.send(
              HttpRequest.newBuilder(URI.create(mailpitUrl() + "/api/v1/message/" + id))
                  .GET()
                  .build(),
              HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      JsonNode detail = JSON.readTree(detailResponse.body());
      return new ReceivedEmail(
          message.path("Subject").asString(),
          detail.path("HTML").asString(),
          detail.path("Text").asString());
    }
    return null;
  }

  private static String mailpitUrl() {
    return "http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025);
  }

  private record ReceivedEmail(String subject, String html, String text) {}

  static final class AdjustableClock extends Clock {

    private volatile Instant instant;

    AdjustableClock(Instant initial) {
      this.instant = initial;
    }

    void set(Instant value) {
      this.instant = value;
    }

    void advance(Duration duration) {
      this.instant = this.instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }

  static final class FlakyJavaMailSender extends JavaMailSenderImpl {

    private int failuresRemaining;

    void failNext(int count) {
      this.failuresRemaining = count;
    }

    @Override
    protected void doSend(
        jakarta.mail.internet.MimeMessage[] mimeMessages, Object[] originalMessages) {
      if (failuresRemaining > 0) {
        failuresRemaining--;
        throw new MailSendException("panne SMTP simulée");
      }
      super.doSend(mimeMessages, originalMessages);
    }
  }
}
