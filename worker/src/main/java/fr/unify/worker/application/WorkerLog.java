package fr.unify.worker.application;

/**
 * Port de journalisation du worker afin que la couche application reste libre de tout framework.
 */
public interface WorkerLog {

  void info(String message, Object... arguments);

  void warn(String message, Object... arguments);

  void error(String message, Object... arguments);
}
