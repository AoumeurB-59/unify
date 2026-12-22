package fr.unify.worker.infrastructure.jobs;

import fr.unify.worker.application.JobProcessor;
import fr.unify.worker.application.PeriodicJobScheduler;
import java.util.Objects;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Déclencheurs planifiés du worker : consommation régulière des jobs dus et mise en file
 * idempotente des traitements périodiques (ADR 0019, ADR 0036).
 */
public class ScheduledJobPoller {

  private final JobProcessor jobProcessor;
  private final PeriodicJobScheduler periodicJobScheduler;

  public ScheduledJobPoller(JobProcessor jobProcessor, PeriodicJobScheduler periodicJobScheduler) {
    this.jobProcessor = Objects.requireNonNull(jobProcessor, "jobProcessor");
    this.periodicJobScheduler =
        Objects.requireNonNull(periodicJobScheduler, "periodicJobScheduler");
  }

  @Scheduled(fixedDelayString = "${unify.worker.polling.interval-ms:5000}")
  public void pollJobs() {
    jobProcessor.processDueJobs();
  }

  @Scheduled(fixedDelayString = "${unify.worker.periodic.enqueue-interval-ms:60000}")
  public void enqueuePeriodicJobs() {
    periodicJobScheduler.enqueueDuePeriodicJobs();
  }
}
