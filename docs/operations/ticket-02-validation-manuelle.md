# Validation manuelle — ticket 02 (observabilité OpenTelemetry et pile Grafana)

Mode opératoire complet pour tester manuellement l'observabilité du socle. Toutes les commandes sont
à lancer depuis **Git Bash** à la racine du dépôt (`unify`).

> La pile Docker est arrêtée par défaut après une session d'implémentation : l'étape 2 la redémarre.

## 0. Prérequis

1. **Docker Desktop démarré** :

   ```bash
   docker info --format '{{.ServerVersion}}'
   # attendu : 29.x
   ```

2. Vérifier Java, Node, Git :

   ```bash
   java -version    # 25
   node --version   # v24.x
   npm --version    # 11.x
   ```

3. Préparer l'environnement local :

   ```bash
   cp .env.example .env
   # .env.example contient GRAFANA_ADMIN_USER=admin et GRAFANA_ADMIN_PASSWORD=change-me-local-dev
   ```

## 1. Vérifier le dépôt et le code

```bash
git status
./mvnw -B verify
```

- Attendu : **BUILD SUCCESS** sur les 6 modules, avec :
  - `SocleApplicationTest` : export OTLP effectif des traces, métriques et logs du backend, et
    corrélation `trace_id`/`span_id` entre la trace HTTP et le log du contrôleur ;
  - `WorkerApplicationTest` : export OTLP effectif des traces, métriques et logs du worker ;
  - Spotless + Checkstyle (0 violation) ; ArchUnit ; JaCoCo ≥ 80 % lignes/branches.

## 2. Démarrer la pile Docker Compose

```bash
docker compose up -d --build
```

- Le **premier build** est long (dépendances Maven/npm dans les images). Les suivants sont rapides.
- Vérifier l'état :

  ```bash
  docker compose ps
  ```

- Attendu : **11 services** démarrés : `postgres`, `keycloak`, `mailpit`, `backend`, `worker`, `web`,
  `otel-collector`, `tempo`, `loki`, `prometheus`, `grafana`.
  - `postgres`, `keycloak`, `mailpit`, `backend`, `worker`, `web`, `prometheus` et `grafana` sont
    `healthy` (`keycloak` peut mettre 1 à 2 minutes).
  - `tempo`, `loki` et `otel-collector` n'ont pas de healthcheck Docker (images distroless) ; les
    vérifier par leurs endpoints (étape 3).
  - Les ports sont liés à `127.0.0.1` uniquement.

- Vérifier les endpoints d'observabilité :

  ```bash
  curl -fsS http://localhost:3000/api/health   # Grafana
  curl -fsS http://localhost:9090/-/healthy    # Prometheus
  curl -fsS http://localhost:3200/ready        # Tempo
  curl -fsS http://localhost:3100/ready        # Loki (peut répondre 503 quelques secondes au démarrage)
  ```

- Vérifier la validation Compose :

  ```bash
  docker compose config --quiet && echo "compose OK"
  ```

## 3. Produire une trace et vérifier les trois signaux

Appeler l'API :

```bash
curl -fsS http://localhost:8080/api/v1/health; echo
curl -fsS http://localhost:8080/actuator/health/readiness; echo
curl -fsS http://localhost:8081/actuator/health/readiness; echo
```

### 3.1 Traces dans Tempo

```bash
curl -fsS "http://localhost:3200/api/search?q=%7B%7D&limit=5"
# attendu : au moins une trace avec rootServiceName = "unify-backend"
# et rootTraceName = "http get /api/v1/health"
```

Récupérer l'identifiant `traceID` de la trace puis :

```bash
curl -fsS "http://localhost:3200/api/traces/<traceID>"
# attendu : batch avec service.name=unify-backend, span "http get /api/v1/health"
```

Le worker produit aussi des traces (`rootServiceName = "unify-worker"`, `http get /actuator/health`).

### 3.2 Logs corrélés dans Loki

Le log `Health check requested` émis par `HealthController` pendant le span doit porter le même
`trace_id` (métadonnée structurée) que la trace :

```bash
curl -fsS --get http://localhost:3100/loki/api/v1/query_range \
  --data-urlencode 'query={service_name="unify-backend"} | trace_id="<traceID>"' \
  --data-urlencode 'limit=5'
# attendu : au moins une ligne "Health check requested" avec trace_id et span_id
```

La même corrélation est visible dans les logs console du backend :

```bash
docker compose logs --tail=20 backend | grep "Health check requested"
# attendu : ligne avec [traceId-spanId], ex. [38f9cab2...-c9b3a198...]
```

### 3.3 Métriques dans Prometheus

L'OTel Collector copie l'attribut de ressource `service.name` en label `service_name` :

```bash
curl -fsS --get http://localhost:9090/api/v1/label/service_name/values
# attendu : ["unify-backend","unify-worker"]

curl -fsS --get http://localhost:9090/api/v1/query \
  --data-urlencode 'query=http_server_requests_milliseconds_count{service_name="unify-backend"}'
# attendu : série avec uri="/api/v1/health", outcome="SUCCESS", status="200"

curl -fsS --get http://localhost:9090/api/v1/query \
  --data-urlencode 'query=jvm_memory_used_bytes{service_name="unify-worker"}'
# attendu : séries de métriques JVM du worker
```

## 4. Vérifier la pile dans Grafana

Ouvrir http://localhost:3000 et se connecter avec `GRAFANA_ADMIN_USER` /
`GRAFANA_ADMIN_PASSWORD` du `.env` (`admin` / `change-me-local-dev` par défaut).

1. **Sources de données** : *Connections → Data sources* — `Prometheus` (défaut), `Loki` et `Tempo`
   sont provisionnées, non modifiables, et répondent au test de connexion.
2. **Trace dans Tempo** : *Explore → Tempo*, chercher `service.name = unify-backend` dans la plage
   horaire récente → la trace `http get /api/v1/health` apparaît. L'ouvrir : le span serveur est
   affiché avec les attributs HTTP (`method`, `status`, `uri`, `outcome`).
3. **Trace → logs** : sur le span, cliquer **Logs for this trace** → Loki s'ouvre filtré par
   `service_name="unify-backend"` et `trace_id="<traceID>"` et affiche le log
   `Health check requested`.
4. **Logs → trace** : dans *Explore → Loki*, requêter `{service_name="unify-backend"}` ; la ligne
   `Health check requested` expose un champ dérivé **Trace ID** (lien) qui ouvre la trace dans Tempo.
5. **Métriques** : dans *Explore → Prometheus*, requêter
   `http_server_requests_milliseconds_count{service_name="unify-backend"}` → les appels à
   `/api/v1/health` sont comptés.
6. **Worker** : dans Tempo, une trace `unify-worker` / `http get /actuator/health` est consultable ;
   dans Loki, `{service_name="unify-worker"}` retourne les logs de démarrage ; dans Prometheus, les
   métriques du worker portent `service_name="unify-worker"`.

## 5. Vérifier la souveraineté et la configuration des exporters

1. **Aucun port exposé publiquement** : toutes les mappings sont `127.0.0.1:<port>->...` :

   ```bash
   docker compose ps --format '{{.Service}} {{.Ports}}'
   ```

2. **Aucun exportateur externe** dans les configurations versionnées :

   ```bash
   grep -RniE "https?://" infra/observability/
   # attendu : uniquement des URL internes (prometheus, loki, tempo) ; aucun service SaaS
   ```

3. **Rapports d'usage/télémétrie désactivés** :
   - `infra/observability/grafana/provisioning/datasources/datasources.yaml` ne contient que des URL
     internes ;
   - `compose.yaml` définit `GF_ANALYTICS_REPORTING_ENABLED=false`,
     `GF_ANALYTICS_CHECK_FOR_UPDATES=false`, `GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES=false`,
     `GF_ANALYTICS_FEEDBACK_LINKS_ENABLED=false` et `GF_NEWS_NEWS_FEED_ENABLED=false` ;
   - `infra/observability/loki.yaml` définit `analytics.reporting_enabled: false` ;
   - `infra/observability/tempo.yaml` définit `usage_report.reporting_enabled: false`.

4. **Exporters standards** : les applications n'utilisent que l'export OTLP
   (`spring-boot-starter-opentelemetry`, appender Logback OpenTelemetry) configuré par
   `OTEL_EXPORTER_OTLP_ENDPOINT` ; changer de backend se fait côté OTel Collector sans réinstrumenter
   le code.

## 6. Vérifier la résilience et le redémarrage

```bash
# Politique de redémarrage de tous les services
docker inspect --format '{{.Name}} restart={{.HostConfig.RestartPolicy.Name}}' $(docker compose ps -q)
# attendu : restart=unless-stopped pour les 11 services

# Arrêt brutal du collector : les applications continuent de répondre
docker kill $(docker compose ps -q otel-collector)
sleep 3
curl -fsS http://localhost:8080/api/v1/health; echo
docker compose ps otel-collector   # relancé automatiquement

# Redémarrage propre d'un composant observé
docker compose restart backend
docker compose logs --tail=20 backend
```

## 7. Nettoyage

```bash
docker compose down          # arrête la pile, conserve les volumes (données + observabilité)
# ou, pour repartir de zéro :
docker compose down -v       # supprime aussi postgres-data, tempo-data, loki-data, prometheus-data, grafana-data
```

## Correspondance avec les critères d'acceptation du ticket

| Critère du ticket 02 | Étapes de test |
|---|---|
| Backend et worker produisent traces, métriques et logs OpenTelemetry exportés en OTLP vers l'OTel Collector | §1 (tests automatisés), §3.1, §3.2, §3.3, §4 (point 6) |
| La pile Grafana auto-hébergée (Grafana, Loki, Tempo, Prometheus, OTel Collector) démarre dans Docker Compose et joint les traces, métriques et logs | §2, §3, §4 |
| Un appel API produit une trace consultable dans Grafana/Tempo, corrélée à ses logs | §3.2, §3.3, §4 (points 2 à 4) |
| Aucune donnée d'observabilité ne sort de l'infrastructure maîtrisée | §2 (ports `127.0.0.1`), §5 |
| Les exporters restent standards : changer de backend ne demande pas de réinstrumenter le code | §5.4 |
