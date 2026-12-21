package fr.unify.app;

import fr.unify.identity.application.PermissionCatalogPort;
import fr.unify.identity.domain.IdentityPermissions;
import fr.unify.person.domain.PersonPermissions;
import fr.unify.shared.domain.Permission;
import java.util.HashSet;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composition root du catalogue des permissions : agrège les catalogues déclarés par chaque
 * contexte métier sans créer de dépendance entre eux (ADR 0021, ADR 0035).
 */
@Configuration(proxyBeanMethods = false)
class PermissionCatalogConfiguration {

  @Bean
  PermissionCatalogPort permissionCatalogPort() {
    Set<Permission> all = new HashSet<>();
    all.addAll(IdentityPermissions.all());
    all.addAll(PersonPermissions.all());
    return () -> Set.copyOf(all);
  }
}
