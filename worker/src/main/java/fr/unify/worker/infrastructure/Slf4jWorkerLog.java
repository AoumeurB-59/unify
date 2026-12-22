package fr.unify.worker.infrastructure;

import fr.unify.worker.application.WorkerLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Adaptateur SLF4J du port de journalisation du worker. */
public class Slf4jWorkerLog implements WorkerLog {

  private static final Logger LOGGER = LoggerFactory.getLogger("fr.unify.worker.jobs");

  @Override
  public void info(String message, Object... arguments) {
    LOGGER.info(message, arguments);
  }

  @Override
  public void warn(String message, Object... arguments) {
    LOGGER.warn(message, arguments);
  }

  @Override
  public void error(String message, Object... arguments) {
    LOGGER.error(message, arguments);
  }
}
