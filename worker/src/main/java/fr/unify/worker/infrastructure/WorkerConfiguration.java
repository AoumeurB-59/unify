package fr.unify.worker.infrastructure;

import fr.unify.identity.application.VerifyAuditChainUseCase;
import fr.unify.identity.infrastructure.persistence.JdbcAuditLogRepositoryAdapter;
import fr.unify.shared.application.DomainEventPublisher;
import fr.unify.shared.infrastructure.outbox.OutboxConfiguration;
import fr.unify.worker.application.EmailChangeMailSender;
import fr.unify.worker.application.EmailChangeNotificationJobHandler;
import fr.unify.worker.application.EmailChangeRequestRepository;
import fr.unify.worker.application.EmailChangeVerificationJobHandler;
import fr.unify.worker.application.JobHandler;
import fr.unify.worker.application.JobProcessor;
import fr.unify.worker.application.JobRepository;
import fr.unify.worker.application.PeriodicJobScheduler;
import fr.unify.worker.application.RetentionPurgeJobHandler;
import fr.unify.worker.application.RetentionRepository;
import fr.unify.worker.application.VerifyAuditChainJobHandler;
import fr.unify.worker.application.WorkerLog;
import fr.unify.worker.infrastructure.jobs.JdbcEmailChangeRequestRepositoryAdapter;
import fr.unify.worker.infrastructure.jobs.JdbcJobRepository;
import fr.unify.worker.infrastructure.jobs.JdbcRetentionRepository;
import fr.unify.worker.infrastructure.jobs.ScheduledJobPoller;
import fr.unify.worker.infrastructure.mail.SmtpEmailChangeMailSender;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Composition root du worker : adaptateurs PostgreSQL, handlers et ordonnanceur intégré. */
@Configuration(proxyBeanMethods = false)
@Import(OutboxConfiguration.class)
public class WorkerConfiguration {

  @Bean
  Clock workerClock() {
    return Clock.systemUTC();
  }

  @Bean
  WorkerLog workerLog() {
    return new Slf4jWorkerLog();
  }

  @Bean
  VerifyAuditChainUseCase verifyAuditChainUseCase(JdbcTemplate jdbcTemplate) {
    return new VerifyAuditChainUseCase(new JdbcAuditLogRepositoryAdapter(jdbcTemplate));
  }

  @Bean
  JobRepository jobRepository(JdbcTemplate jdbcTemplate) {
    return new JdbcJobRepository(jdbcTemplate);
  }

  @Bean
  RetentionRepository retentionRepository(JdbcTemplate jdbcTemplate) {
    return new JdbcRetentionRepository(jdbcTemplate);
  }

  @Bean
  RetentionPurgeJobHandler retentionPurgeJobHandler(
      RetentionRepository retentionRepository, Clock workerClock, WorkerLog workerLog) {
    return new RetentionPurgeJobHandler(retentionRepository, workerClock, workerLog);
  }

  @Bean
  VerifyAuditChainJobHandler verifyAuditChainJobHandler(
      VerifyAuditChainUseCase verifyAuditChainUseCase, WorkerLog workerLog) {
    return new VerifyAuditChainJobHandler(verifyAuditChainUseCase, workerLog);
  }

  @Bean
  EmailChangeRequestRepository emailChangeRequestRepository(JdbcTemplate jdbcTemplate) {
    return new JdbcEmailChangeRequestRepositoryAdapter(jdbcTemplate);
  }

  @Bean
  EmailChangeMailSender emailChangeMailSender(
      JavaMailSender mailSender,
      @Value("${unify.email.from:no-reply@unify.local}") String from,
      @Value("${unify.email.from-name:Unify}") String fromName,
      @Value("${unify.email.reply-to:}") String replyTo,
      @Value("${unify.email.web-base-url:http://localhost:5173}") String webBaseUrl) {
    return new SmtpEmailChangeMailSender(mailSender, from, fromName, replyTo, webBaseUrl);
  }

  @Bean
  EmailChangeVerificationJobHandler emailChangeVerificationJobHandler(
      EmailChangeRequestRepository repository,
      EmailChangeMailSender mailSender,
      Clock workerClock,
      WorkerLog workerLog) {
    return new EmailChangeVerificationJobHandler(repository, mailSender, workerClock, workerLog);
  }

  @Bean
  EmailChangeNotificationJobHandler emailChangeNotificationJobHandler(
      EmailChangeRequestRepository repository,
      EmailChangeMailSender mailSender,
      Clock workerClock,
      WorkerLog workerLog) {
    return new EmailChangeNotificationJobHandler(repository, mailSender, workerClock, workerLog);
  }

  @Bean
  JobProcessor jobProcessor(
      JobRepository jobRepository,
      List<JobHandler> handlers,
      Clock workerClock,
      WorkerLog workerLog,
      @Value("${unify.worker.jobs.batch-size:10}") int batchSize,
      @Value("${unify.worker.jobs.lock-duration-seconds:120}") long lockDurationSeconds,
      @Value("${unify.worker.jobs.retry-delay-seconds:30}") long retryDelaySeconds) {
    return new JobProcessor(
        jobRepository,
        handlers,
        workerClock,
        workerLog,
        batchSize,
        Duration.ofSeconds(lockDurationSeconds),
        Duration.ofSeconds(retryDelaySeconds));
  }

  @Bean
  PeriodicJobScheduler periodicJobScheduler(
      DomainEventPublisher domainEventPublisher,
      PlatformTransactionManager transactionManager,
      Clock workerClock,
      @Value("${unify.worker.periodic.interval-seconds:86400}") long intervalSeconds) {
    return new PeriodicJobScheduler(
        domainEventPublisher,
        new TransactionTemplate(transactionManager),
        workerClock,
        Duration.ofSeconds(intervalSeconds));
  }

  @Bean
  ScheduledJobPoller scheduledJobPoller(
      JobProcessor jobProcessor, PeriodicJobScheduler periodicJobScheduler) {
    return new ScheduledJobPoller(jobProcessor, periodicJobScheduler);
  }
}
