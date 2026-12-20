# Observabilité OpenTelemetry sur pile Grafana auto-hébergée

L'instrumentation est **OpenTelemetry** (traces, métriques, logs) dans le backend et le worker, collectée par un OTel Collector. Le backend d'observabilité et les alertes sont la **pile Grafana OSS auto-hébergée** (Grafana, Loki pour les logs, Tempo pour les traces, Mimir ou Prometheus pour les métriques), déployée en Docker Compose sur l'infrastructure française.

## Considered Options

- **OpenObserve** auto-hébergé : écarté — plus léger à exploiter, mais moins standard et moins documenté pour des agents IA.
- Solution **SaaS** : écartée — incompatible avec la souveraineté et la maîtrise complète (§25).
- **ELK** : écarté — plus lourd et moins homogène avec OpenTelemetry.

## Consequences

- Aucune donnée d'observabilité ne sort de l'infrastructure maîtrisée.
- La pile consomme des ressources du serveur auto-hébergé (ADR 0024) et doit être dimensionnée en conséquence.
- Les exporters OpenTelemetry restent standard : un autre backend peut être branché sans réinstrumenter.
- Les alertes d'indisponibilité et de sécurité (§24, §28.2) s'appuient sur cette pile.

## Décision d'implémentation (ticket 02, 2026-12-20)

- **Instrumentation** : `spring-boot-starter-opentelemetry` 4.2.1 dans `backend/app` et `worker`
  (registre Micrometer OTLP, pont Micrometer Tracing → OpenTelemetry, exporteur OTLP), complété par
  `opentelemetry-logback-appender-1.0` configuré dans `logback-spring.xml` et installé par une
  configuration Spring (`OpenTelemetryLoggingConfiguration`) dans chaque application.
- **Export** : OTLP/HTTP sur le port 4318 (`management.opentelemetry.otlp.endpoint`, surchargeable par
  `OTEL_EXPORTER_OTLP_ENDPOINT`), échantillonnage par défaut à 100 % (surchargeable par
  `OTEL_TRACES_SAMPLING_PROBABILITY`), attributs de ressource
  `service.name` (`unify-backend`/`unify-worker`) et `deployment.environment.name`.
- **Collecteur** : `otel/opentelemetry-collector-contrib:0.167.0` reçoit OTLP gRPC/HTTP et exporte les
  traces vers Tempo (`otlp_grpc`), les logs vers Loki (`otlp_http` sur `/otlp`) et les métriques en
  Prometheus (port interne 8889, scrapé par Prometheus) après copie des attributs de ressource
  `service.name`/`deployment.environment.name` en labels.
- **Pile Grafana OSS** : Grafana 13.4.0, Loki 3.7.11, Tempo 3.1.2, Prometheus 3.17.0 (choisi plutôt que
  Mimir pour le développement local : nœud unique, stockage TSDB et PromQL standard). Grafana est
  provisionné avec les trois sources de données, le champ dérivé Loki `trace_id` → Tempo et
  « Logs for this trace » Tempo → Loki (`service.name` → `service_name`).
- **Corrélation** : les logs émis dans un span portent `trace_id`/`span_id` en métadonnées structurées
  Loki (et `traceId`/`spanId` issus du MDC Logback) ; le format console affiche `[traceId-spanId]`.
- **Souveraineté** : ports d'observabilité liés à `127.0.0.1` ; aucun exportateur externe configuré ;
  rapports d'usage et télémétrie Grafana/Loki/Tempo désactivés (`GF_ANALYTICS_*`, `GF_NEWS_*`,
  `analytics.reporting_enabled: false`, `usage_report.reporting_enabled: false`).
- **Tests** : `SocleApplicationTest` et `WorkerApplicationTest` démarrent un serveur OTLP de capture en
  processus et vérifient l'export effectif des traces, métriques et logs par service, ainsi que la
  corrélation `trace_id`/`span_id` entre la trace HTTP et le log du contrôleur.
- **Stockage local** : les données d'observabilité sont conservées dans des volumes Docker dédiés
  (`tempo-data`, `loki-data`, `prometheus-data`, `grafana-data`) et supprimées par `docker compose down -v`.
