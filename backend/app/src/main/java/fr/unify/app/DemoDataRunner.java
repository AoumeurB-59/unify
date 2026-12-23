package fr.unify.app;

import fr.unify.identity.application.DemoDataLoadResult;
import fr.unify.identity.application.LoadDemoDataUseCase;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;

/**
 * Charge les données de démonstration fictives au démarrage de l'application, lorsque le profil
 * {@code dev} ou {@code test} est actif et que {@code unify.demo.enabled=true} (configuration
 * absente des profils de production). En mode commande explicite (amorçage du premier
 * Administrateur par argument dédié ou vérification de la chaîne d'audit), le chargement est ignoré
 * afin de ne pas créer d'administrateur fictif ni d'e-mail parasites. Un démarrage serveur avec
 * {@code UNIFY_BOOTSTRAP_ENABLED=true} n'est pas un mode commande : le chargement normal s'applique
 * si le profil et la propriété de démonstration sont actifs.
 */
public final class DemoDataRunner implements ApplicationRunner {

  private static final Logger LOGGER = LoggerFactory.getLogger(DemoDataRunner.class);

  private final LoadDemoDataUseCase useCase;
  private final Environment environment;

  public DemoDataRunner(LoadDemoDataUseCase useCase, Environment environment) {
    this.useCase = Objects.requireNonNull(useCase, "useCase");
    this.environment = Objects.requireNonNull(environment, "environment");
  }

  @Override
  public void run(ApplicationArguments args) {
    if (UnifyApplication.isCommandMode(environment)) {
      LOGGER.info("Mode commande actif : chargement des données de démonstration ignoré.");
      return;
    }
    DemoDataLoadResult result = useCase.load(DemoAccounts.fakeAccounts());
    LOGGER.info(
        "Données de démonstration (dev/test) chargées : {} comptes créés, {} déjà présents.",
        result.created(),
        result.existing());
  }
}
