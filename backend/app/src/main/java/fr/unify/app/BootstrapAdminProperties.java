package fr.unify.app;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Paramètres de la commande d'amorçage du premier Administrateur (ADR 0032). Aucune valeur n'est
 * codée en dur : tout provient des arguments de ligne de commande ou des variables d'environnement.
 */
@ConfigurationProperties(prefix = "unify.bootstrap")
public record BootstrapAdminProperties(
    boolean enabled,
    String email,
    String lastName,
    String firstName,
    String birthDate,
    String phone) {}
