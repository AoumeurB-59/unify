package fr.unify.worker.infrastructure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Active l'ordonnanceur Spring intégré du worker, désactivable pour les tests et le diagnostic. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(
    prefix = "unify.worker.scheduling",
    name = "enabled",
    havingValue = "true",
    matchIfMissing = true)
class WorkerSchedulingConfiguration {}
