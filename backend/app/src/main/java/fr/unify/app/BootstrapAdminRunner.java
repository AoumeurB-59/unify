package fr.unify.app;

import fr.unify.identity.application.BootstrapAdministratorCommand;
import fr.unify.identity.application.BootstrapAdministratorResult;
import fr.unify.identity.application.BootstrapFirstAdministratorUseCase;
import fr.unify.identity.application.BootstrapStatus;
import fr.unify.identity.application.InvalidPersonDraftException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/**
 * Exécute la commande d'amorçage du premier Administrateur (ADR 0032) lorsque {@code
 * unify.bootstrap.enabled=true}, puis signale l'état créé ou déjà initialisé.
 */
public final class BootstrapAdminRunner implements ApplicationRunner {

  private static final Logger LOGGER = LoggerFactory.getLogger(BootstrapAdminRunner.class);

  private final BootstrapAdminProperties properties;
  private final BootstrapFirstAdministratorUseCase useCase;

  public BootstrapAdminRunner(
      BootstrapAdminProperties properties, BootstrapFirstAdministratorUseCase useCase) {
    this.properties = Objects.requireNonNull(properties, "properties");
    this.useCase = Objects.requireNonNull(useCase, "useCase");
  }

  @Override
  public void run(ApplicationArguments args) {
    BootstrapAdministratorResult result = bootstrap();
    if (result.status() == BootstrapStatus.ALREADY_INITIALIZED) {
      LOGGER.info(
          "Un Administrateur existe déjà : aucun doublon créé (compte={}, personne={}, sujet={}).",
          result.accountId(),
          result.personId(),
          result.subject());
    } else {
      LOGGER.info(
          "Premier Administrateur créé : compte={}, personne={}, sujet={} ; lien d'activation"
              + " envoyé par e-mail.",
          result.accountId(),
          result.personId(),
          result.subject());
    }
  }

  private BootstrapAdministratorResult bootstrap() {
    try {
      return useCase.bootstrap(
          new BootstrapAdministratorCommand(
              blankToNull(properties.lastName()),
              blankToNull(properties.firstName()),
              parseBirthDate(properties.birthDate()),
              blankToNull(properties.email()),
              blankToNull(properties.phone())));
    } catch (InvalidPersonDraftException exception) {
      String details =
          exception.violations().stream()
              .map(violation -> violation.field() + "=" + violation.code())
              .collect(Collectors.joining(", "));
      throw new IllegalArgumentException(
          "Données du premier Administrateur invalides : " + details, exception);
    }
  }

  private static LocalDate parseBirthDate(String raw) {
    String value = blankToNull(raw);
    if (value == null) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException exception) {
      throw new IllegalArgumentException(
          "Date de naissance invalide (format attendu AAAA-MM-JJ) : " + value, exception);
    }
  }

  private static String blankToNull(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
