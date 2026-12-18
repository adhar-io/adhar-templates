# ${{ values.name }}

${{ values.description }}

A Spring Boot microservice pre-configured with **Adhar Kit** (`adhar-kit-starter`
— observability, security, resilience, health), scaffolded by Adhar. It ships
through the platform's **secure supply chain** with **progressive delivery**:

```
git push → buildpacks (Maven build) → Harbor → trivy scan → cosign sign
        → kyverno verifies the signature → ArgoCD → Argo Rollouts (canary)
```

Traces, metrics and logs are exported via OpenTelemetry (OTLP) to the platform
collector and land in Tempo, Mimir and Loki — no wiring required.

## Adhar Kit

`adhar-kit-parent` / `adhar-kit-starter` resolve from the platform's **Nexus**
(`maven-public`, see `settings.xml`), published by the `adhar-kit` release
pipeline. The build points Maven at it via `BP_MAVEN_SETTINGS_PATH` (`project.toml`).
{%- if values.withDatabase or values.withCache or values.withKafka %}

## Backing services

Provisioned from `deploy/` alongside the app and injected as Spring's own
environment variables — nothing in the code holds a hostname or a password.

| Service | Manifest | Wired in as |
|---|---|---|
{%- if values.withDatabase %}
| PostgreSQL (CloudNativePG) | `deploy/database.yaml` | `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` |
{%- endif %}
{%- if values.withCache %}
| Valkey cache (TTL `${{ values.cacheTtl }}`) | `deploy/cache.yaml` | `SPRING_DATA_REDIS_URL` → adhar-kit-cache, the `@Cacheable` store |
{%- endif %}
{%- if values.withKafka %}
| Kafka, topic `${{ values.kafkaTopic }}` | `deploy/kafka.yaml` | `SPRING_KAFKA_BOOTSTRAP_SERVERS` |
{%- endif %}
{%- endif %}
{%- if values.inServiceBatch %}

## In-service batch jobs

Small, frequent or business-hours jobs run inside this service on Adhar Kit's
clustered Quartz scheduler (design 0025 §5.20). The sample,
`batch/SettlementJobConfiguration`, settles a business day's
`public.payments` into `public.settlements`:

| Trigger | When | Identity |
|---|---|---|
| `close` | a Quartz cron, 18:00 UTC, on the `weekdays` calendar | `businessDate` = the slot's date, `cycle=close` |
| `intraday` | every 15 minutes, 09:00–17:00 UTC, on the `weekdays` calendar | `businessDate` = the slot's date, `cycle=intraday` |

- **Once across the replicas.** The schedule is one clustered Quartz store in
  schema `batch` of this service's database, beside Spring Batch's
  JobRepository, both migrated by the kit. A slot runs on one replica.
- **Once per identity.** A run's identity is its business date and cycle: a
  fire of a COMPLETED identity is skipped, a FAILED one restarts from its last
  commit — so `intraday` keeps trying every 15 minutes until the day settles.
- **A replica dying mid-run** is re-fired on another replica, which resumes
  after the last commit (`QuartzRestartIT` proves it on every build).
- **Started by the service itself:** `BatchTriggers.fireNow("settlementJob",
  Map.of("businessDate", "2026-11-03"))` stores a durable one-shot trigger
  keyed by the run's name, so asking twice is one run.
- **Seen in the Console** (Develop → Batch) **and** `adhar batch schedules`,
  from the `${{ values.name }}-batch-schedules` ConfigMap every replica writes
  (its Role is in `deploy/base/rbac.yaml`). They are read-only there: an
  in-service run is not a Kubernetes object.
- **Alerted** by `BatchInServiceRunFailed` and `BatchInServiceScheduleStalled`
  in `deploy/base/alerts.yaml`.

The scheduler, the calendar and the JVM all run in UTC (see
`application.properties`). A job that is long, heavy, partitioned, or that
operators must run, stop and restart belongs in a platform `BatchJob` (the
`springboot-batch-service` template) instead: an in-service run shares this
pod with its request traffic, and a rollout stops it.
{%- endif %}
{%- if values.withTemporal %}

## Durable workflows (Temporal client)

This service starts, signals and queries durable workflows; it runs none
itself. `deploy/base/durableworker.yaml` declares it to the platform as a
`DurableWorker` with `mode: client`: in each environment the platform gives it
its own Keycloak client and the `ADHAR_TEMPORAL_*` connection, and
`adhar-kit-temporal` connects with TLS and that token. The Temporal namespace is
the environment's; the service never chooses it.

Start a workflow that a worker runs (for example a service scaffolded from
`springboot-temporal-worker`) through the `WorkflowClient` bean, on that
worker's task queue:

```java
OrderFulfilmentWorkflow order = workflowClient.newWorkflowStub(OrderFulfilmentWorkflow.class,
        WorkflowOptions.newBuilder().setTaskQueue("orders").setWorkflowId("order-" + orderId).build());
WorkflowClient.start(order::fulfil, request);
```

Or request a run of a canvas workflow (a `DurableWorkflow`) as this service,
after granting the Role commented in `deploy/base/rbac.yaml`:

```java
DurableRunRef run = durableWorkflows.start("release-check", Map.of("version", version));
```

Either way the workflow runs with this SERVICE's identity, not the caller's:
decide in the service who may cause which run. Locally, `docker compose up -d`
starts Temporal's development server on `localhost:7233` (UI on
`http://localhost:8233`); the API tests use the Temporal starter's in-process
test server.
{%- endif %}

## Workflows

`deploy/base/workflows/` holds this service's Argo Workflows definitions
(WorkflowTemplates, CronWorkflows, WorkflowEventBindings), one file each,
listed in that directory's `kustomization.yaml`. They deploy with the service
and are promoted dev → test → prod with the image, so what runs in test and
production is what was merged: there the platform admits workflow definitions
only from Argo CD. Write the YAML here, or design one in the console's
workflow designer and publish it into this directory. Runs use the
`adhar-workflow` service account the platform provides in each environment;
leave `serviceAccountName` unset. A definition here needs the platform's Argo
Workflows (the `argo-workflows` package, off in the local profile): on a
cluster without it the service's sync fails.
{%- if values.withWorkflows and values.withDatabase %}

`db-migration-check.yaml` is a working example. It checks the service's
database from inside the environment: it connects with the credential
CloudNativePG minted, confirms that the tables you name exist, and reports the
migration history (Flyway, Liquibase or Alembic), failing on a failed Flyway
migration. It only reads.

```bash
adhar workflow submit --from template/${{ values.name }}-db-migration-check \
  -n <project>-dev -p requiredTables=<table>,<schema>.<table> --watch
```
{%- endif %}

## Endpoints

{% if values.withAuth -%}
Every endpoint except `/`, the actuator and the API documentation
(`/openapi.yaml`, `/swagger-ui.html`) requires a bearer JWT from the platform's
Keycloak realm `adhar` (`Authorization: Bearer <token>`).
{%- else -%}
Every endpoint is public. See `application.properties` to require a Keycloak JWT.
{%- endif %}

| Path | Purpose |
|---|---|
| `/` | Service info |
| `/actuator/health` | Actuator health |
| `/actuator/health/liveness`, `/readiness` | Kubernetes probes |
| `/openapi.yaml` | The contract, `api/openapi.yaml`, as committed |
| `/swagger-ui.html` | Swagger UI on that contract; "Try it out" calls this instance |
{%- if values.withDatabase %}
| `/db` | Checks the PostgreSQL connection |
{%- endif %}
{%- if values.withCache %}
| `GET /cache/{key}` | Cached lookup — slow the first time, instant after (any replica) |
| `DELETE /cache/{key}` | Evicts a key |
{%- endif %}
{%- if values.withKafka %}
| `POST /events` | Publishes the request body to `${{ values.kafkaTopic }}` |
| `GET /events` | Last 20 events this replica consumed |
{%- endif %}

### API first

The contract is `api/openapi.yaml`, registered in the catalog as
`${{ values.name }}-api` (the Console lists it under Design → API & Spec), and
the code follows it:

1. Change the operation in `api/openapi.yaml` (a path, a parameter, a schema;
   give a new operation a `tags:` entry, which names its interface).
2. `mvn compile` regenerates the interfaces in `io.adhar.service.api` (one per
   tag: `ServiceApi`{% if values.withDatabase %}, `DatabaseApi`{% endif %}{% if values.withCache %}, `CacheApi`{% endif %}{% if values.withKafka %}, `EventsApi`{% endif %}) and the models in
   `io.adhar.service.api.model`, under `target/generated-sources/openapi`.
   Nothing generated is committed.
3. Implement the interface in a `@RestController`. A controller that no
   longer matches the contract does not compile.

Swagger UI at `/swagger-ui.html` shows the committed file (served at
`/openapi.yaml`), so what a client reads there is what the catalog publishes;
the Karate tests check the running service against it. The `actuator`
operations are documented but not generated (`api/.openapi-generator-ignore`):
Spring Boot serves them.

## Layout

```
.
├── pom.xml              # adhar-kit-parent + adhar-kit-starter
├── settings.xml         # platform Nexus (maven-public)
├── compose.yaml         # local backing services for `mvn spring-boot:run`
├── project.toml         # buildpack: BP_MAVEN_SETTINGS_PATH
├── api/openapi.yaml     # the HTTP contract: generates io.adhar.service.api, served at /openapi.yaml
├── src/main/java/io/adhar/service/
│   ├── Application.java
│   ├── HelloController.java
{%- if values.withCache %}
│   ├── cache/           # LookupService (@Cacheable) + CacheController
{%- endif %}
{%- if values.withKafka %}
│   ├── events/          # EventController (KafkaTemplate + @KafkaListener)
{%- endif %}
{%- if values.inServiceBatch %}
│   ├── batch/           # SettlementJobConfiguration: the in-service batch job
{%- endif %}
├── src/main/resources/application.properties
└── deploy/              # GitOps tree — ArgoCD syncs this
    ├── rollout.yaml     # Argo Rollout (canary) of the SIGNED image
    ├── service.yaml
    ├── httproute.yaml   # https://${{ values.hostname }}:8443
{%- if values.withDatabase %}
    ├── database.yaml    # CloudNativePG Postgres → SPRING_DATASOURCE_*
{%- endif %}
{%- if values.withCache %}
    ├── cache.yaml       # Valkey (control plane) → SPRING_DATA_REDIS_URL
{%- endif %}
{%- if values.withKafka %}
    ├── kafka.yaml       # Strimzi Kafka + topic → SPRING_KAFKA_BOOTSTRAP_SERVERS
{%- endif %}
{%- if values.withTemporal %}
    ├── durableworker.yaml # Temporal client: Keycloak client + ADHAR_TEMPORAL_* (mode: client)
{%- endif %}
    └── workflows/       # Argo Workflows definitions, promoted with the image
```

## Local development

Requires JDK 25 and Maven 3.9+.

```sh
{%- if values.withDatabase or values.withCache or values.withKafka or values.withTemporal %}
docker compose up -d          # the backing services (and Temporal) on localhost
{%- endif %}
mvn -s settings.xml spring-boot:run
```

While it runs:

- **Arconia Dev UI** at <http://localhost:${{ values.port }}/a/dev>: the
  configuration properties and where each value came from, the environment,
  loggers (change a level live), the log stream and the auto-configurations
  in effect. It answers only requests to localhost, and exists only in
  `spring-boot:run`: the dependency is optional, so the packaged jar (and the
  image) leaves it out.
- **Swagger UI** at <http://localhost:${{ values.port }}/swagger-ui.html>, on the
  committed contract.
{%- if values.withCache %}

```sh
curl localhost:${{ values.port }}/cache/hello    # ~500 ms
curl localhost:${{ values.port }}/cache/hello    # instant, same computedAt
```
{%- endif %}
{%- if values.withKafka %}

```sh
curl -X POST localhost:${{ values.port }}/events -H 'Content-Type: text/plain' -d 'hello'
curl localhost:${{ values.port }}/events         # ["hello"]
```
{%- endif %}

Access the deployed service at `https://${{ values.hostname }}:8443`.
