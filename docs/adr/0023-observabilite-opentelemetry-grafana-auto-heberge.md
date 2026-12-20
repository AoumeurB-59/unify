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
