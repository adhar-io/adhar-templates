# ${{ values.name }}

${{ values.description }}

A Quarkus REST service scaffolded by Adhar, **contract first** from
`api/openapi.yaml`. It ships through the platform's **secure supply chain** with
**progressive delivery**:

```
git push → buildpacks (Maven → uber-jar) → Harbor → trivy scan → cosign sign
        → kyverno verifies the signature → ArgoCD → Argo Rollouts (canary)
```

Traces (quarkus-opentelemetry) and metrics (Micrometer: OTLP to the platform
collector, and Prometheus at `/q/metrics` for the PodMonitor) land in
Tempo/Mimir; logs go to stdout → Loki.

## The API contract

`api/openapi.yaml` is the source of truth, registered in the catalog as
`${{ values.name }}-api` (the Console lists it under Design → API & Spec):

1. **The code follows it.** Every build generates the JAX-RS interfaces and
   their models from it (`openapi-generator-maven-plugin`, generator
   `jaxrs-spec`, into `target/generated-sources/openapi`, packages
   `io.adhar.service.api` and `io.adhar.service.api.model`). The resource
   classes `implements` them, so a resource that drifts from the contract does
   not compile. Only the application's operations are generated — those tagged
   `service`, `database`, `cache` or `events` (the `FILTER` in `pom.xml`); what
   Quarkus serves itself (`health`, `metrics`) is documented, not generated.
2. **The service serves it.** The build copies it to `META-INF/openapi.yaml`;
   SmallRye OpenAPI serves that file at `/q/openapi` with code scanning off, and
   Swagger UI shows it at `/q/swagger-ui` — in every environment.
3. **The tests check it.** The Karate features in `src/test/resources/karate`
   call the running service on these paths, and `openapi.feature` checks that
   `/q/openapi` is this document.

To add an endpoint: add the operation (with an `operationId` and one of the
tags above) to `api/openapi.yaml`, run `mvn compile`, and implement the new
method the compiler asks for.

## Endpoints

{% if values.withAuth -%}
Every endpoint except `/`, `/healthz`, `/q/health*`, `/q/metrics`, `/q/openapi`
and `/q/swagger-ui` requires a bearer JWT from the platform's Keycloak realm
`adhar` (`Authorization: Bearer <token>`).
{%- else -%}
Every endpoint is public. See `docs/architecture.md` to require a Keycloak JWT.
{%- endif %}

| Path | Purpose |
|---|---|
| `/` | Service info |
| `/healthz` | The probe the Rollout calls |
| `/q/health`, `/q/health/live`, `/q/health/ready` | SmallRye Health |
| `/q/metrics` | Prometheus metrics (scraped by the PodMonitor) |
| `/q/openapi`, `/q/swagger-ui` | The API contract and Swagger UI |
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
{%- if values.withDatabase or values.withCache or values.withKafka or values.withAuth %}

## Backing services

Provisioned from `deploy/` alongside the app and injected as Quarkus's own
environment variables — nothing in the code holds a hostname or a password.
Locally, Quarkus **Dev Services** start each one in a container instead.

| Service | Manifest | Wired in as | Locally |
|---|---|---|---|
{%- if values.withAuth %}
| Keycloak realm `adhar` | the platform's | `QUARKUS_OIDC_AUTH_SERVER_URL` (quarkus-oidc) | Dev Services Keycloak |
{%- endif %}
{%- if values.withDatabase %}
| PostgreSQL (CloudNativePG) | `deploy/base/database.yaml` | `QUARKUS_DATASOURCE_JDBC_URL` / `_USERNAME` / `_PASSWORD` | Dev Services PostgreSQL |
{%- endif %}
{%- if values.withCache %}
| Valkey cache (TTL `${{ values.cacheTtl }}`) | `deploy/base/cache.yaml` | `QUARKUS_REDIS_HOSTS` → quarkus-redis-cache, the `@CacheResult` store | Dev Services Valkey |
{%- endif %}
{%- if values.withKafka %}
| Kafka, topic `${{ values.kafkaTopic }}` | `deploy/base/kafka.yaml` | `KAFKA_BOOTSTRAP_SERVERS` | Dev Services Kafka |
{%- endif %}
{%- endif %}
{%- if values.inServiceBatch %}

## In-service batch jobs

Small, frequent or business-hours jobs run inside this service on Quarkus's
**Quartz** scheduler, clustered through a JDBC job store in schema `batch` of
the service's own database (Flyway creates it: `src/main/resources/db/migration`).
The sample, `batch/SettlementJob`, settles a business day's `public.payments`
into `public.settlements`:

| Trigger | When | Identity |
|---|---|---|
| `settlement-close` | a Quartz cron, 18:00 UTC, on business days | the slot's date, cycle `close` |
| `settlement-intraday` | every 15 minutes, 09:00–17:00 UTC, on business days | the slot's date, cycle `intraday` |

- **Once across the replicas.** Every replica shares the one clustered
  schedule; a slot fires on one of them, and `@Nonconcurrent` keeps runs of a
  trigger from overlapping anywhere in the cluster.
- **Once per identity.** A completed identity is skipped when it fires again;
  a run is one transaction, so a failed or interrupted one commits nothing and
  the next fire runs it again.
- **Business days** come from `batch/BusinessCalendar`: no weekends, no
  `batch.calendar.holidays` (application.properties).
- **Seen** in the Dev UI's Scheduler panel locally, and on `/q/metrics`
  (`scheduled_methods_*`); **alerted** by `BatchInServiceRunFailed` and
  `BatchInServiceRunStuck` in `deploy/base/alerts.yaml`.

A job that is long, heavy, partitioned, or that operators must run, stop and
restart belongs in a platform `BatchJob` (a batch template) instead: an
in-service run shares this pod with its request traffic, and a rollout stops it.
{%- endif %}
{%- if values.withTemporal %}

## Durable workflows (Temporal client)

This service starts, signals and queries durable workflows; it runs none
itself. `deploy/base/durableworker.yaml` declares it to the platform as a
`DurableWorker` with `mode: client`: in each environment the platform gives it
its own Keycloak client and the `ADHAR_TEMPORAL_*` connection, and
`temporal/TemporalClientProducer` connects with TLS against the platform's CA
and that client's token (`ClientCredentialsTokens`). The Temporal namespace is
the environment's; the service never chooses it.

Start a workflow that a worker runs (for example a service scaffolded from
`springboot-temporal-worker`) through the injected `WorkflowClient`, on that
worker's task queue:

```java
@Inject WorkflowClient workflowClient;

OrderFulfilmentWorkflow order = workflowClient.newWorkflowStub(OrderFulfilmentWorkflow.class,
        WorkflowOptions.newBuilder().setTaskQueue("orders").setWorkflowId("order-" + orderId).build());
WorkflowClient.start(order::fulfil, request);
```

The workflow runs with this SERVICE's identity, not the caller's: decide in the
service who may cause which run. Locally, `docker compose up -d` starts
Temporal's development server on `localhost:7233` (UI on
`http://localhost:8233`); the API tests use the SDK's in-process test server.
`/q/health/ready` reports whether Temporal answers.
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

## Local development

Requires JDK 21+, Maven 3.9+ and a Docker engine (Dev Services start the
backing services in containers; the development container has all three).

```sh
{%- if values.withTemporal %}
docker compose up -d          # Temporal's development server
{%- endif %}
mvn quarkus:dev
```

`quarkus:dev` live-reloads the code on every request and starts, through
**Dev Services**, everything the service was created with{% if values.withAuth or values.withDatabase or values.withCache or values.withKafka %} ({% if values.withAuth %}Keycloak {% endif %}{% if values.withDatabase %}PostgreSQL {% endif %}{% if values.withCache %}Valkey {% endif %}{% if values.withKafka %}Kafka{% endif %}){% endif %}.
Then open:

| URL | What |
|---|---|
| http://localhost:${{ values.port }}/q/dev-ui | **Dev UI** — configuration, CDI beans, endpoints, health, Swagger UI{% if values.withAuth %}, OpenID Connect (log in to the Dev Services Keycloak as `alice`/`alice` and call the API with the token){% endif %}{% if values.inServiceBatch %}, the Scheduler (pause, resume, run a job now){% endif %}{% if values.withCache %}, caches{% endif %}{% if values.withKafka %}, Kafka topics and messages{% endif %}{% if values.withDatabase %}, the datasource{% endif %} and the Dev Services' connection settings |
| http://localhost:${{ values.port }}/q/swagger-ui | Swagger UI on `api/openapi.yaml` |
| http://localhost:${{ values.port }}/ | the service |

In the development container the port is forwarded, and the application
listens on every interface (`quarkus.http.host=0.0.0.0`), so the same URLs work
from the host's browser. Press `h` in the `quarkus:dev` terminal for its
commands (`r` re-runs the tests, `s` restarts — needed after editing
`api/openapi.yaml`, which is generated and copied at build time).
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

Tests: `mvn test` (unit tests{% if values.inServiceBatch %}, and the batch job on a Dev Services PostgreSQL{% endif %}), `mvn verify` (also `ApiIT`, the Karate API
tests against the packaged application with Dev Services, and `RolloutEnvIT`,
which starts it with the Rollout's environment).

Access the deployed service at `https://${{ values.hostname }}:8443`.
