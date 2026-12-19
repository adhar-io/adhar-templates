<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/adhar-logo-dark.svg">
  <img src=".github/assets/adhar-logo.svg" alt="Adhar" width="220">
</picture>

# Adhar Templates - Golden paths for the Adhar IDP

[![Backstage Software Templates](https://img.shields.io/badge/Backstage-Software%20Templates-9BF0E1?logo=backstage&logoColor=white)](https://backstage.io/docs/features/software-templates/)
[![GitOps: Argo CD](https://img.shields.io/badge/GitOps-Argo%20CD-EF7B4D?logo=argo&logoColor=white)](https://argo-cd.readthedocs.io/)
[![Supply chain: signed](https://img.shields.io/badge/supply%20chain-cosign%20%2B%20kyverno-3B82F6)](#the-secure-supply-chain)
[![Control plane: Crossplane](https://img.shields.io/badge/control%20plane-Crossplane-8B5CF6?logo=data%3Aimage%2Fsvg%2Bxml%3Bbase64%2CPHN2ZyBmaWxsPSIjZmZmIiB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHZpZXdCb3g9IjAgMCA5MDAgOTAwIj48cGF0aCBkPSJNNDcxLjIyMjg4LDY2OS43MTc4OVY3OTAuNDU2MDhjMCwxNi44MjQxOS0xMC45NTU5LDMwLjUyNjA4LTI0LjQwNjkxLDMwLjUyNjA4LTEzLjQ2NDkyLDAtMjQuNDA2OTItMTMuNjg3OTQtMjQuNDA2OTItMzAuNTI2MDhWNjY5LjcxNzg5aDQ4LjgxMzgzTTQ5My41ODA3NSw2NDcuMzZINDAwLjAzNzI0Vjc5MC40NTYwOGMwLDI5LjIxNTgzLDIwLjkzNjEyLDUyLjg4Mzk1LDQ2Ljc2NDc4LDUyLjg4Mzk1LDI1Ljg0MjYxLDAsNDYuNzY0NzctMjMuNjY4MTIsNDYuNzY0NzctNTIuODgzOTVWNjQ3LjM2WiIvPjxwYXRoIGQ9Ik01ODguNTYsMTU0LjA3ODUzYTE2My4yODM0MywxNjMuMjgzNDMsMCwwLDEsMjUuODI4NzEsODEuNDE2NzRjLjExMTUzLDIuNTM2ODguMTgxMjEsNS4xMjk0OC4xODEyMSw3LjcwODE4LDAsMi41MzY4OC0uMDY5NjgsNS4xNzEzMS0uMTk1MTcsNy44NjE1bC0uMDU1NzIsMS4xMDExNi4wNTU3MiwxLjEwMTE2Yy4wNDE4Ni42NDExOS4wODM2MywxLjI2ODQ0LjEyNTQ5LDEuOTA5NjEuMDU1NzMuODY0Mi4xMjU0OSwxLjY4NjYxLjEyNTQ5LDIuMTc0NDZ2ODcuNjg5MjJMMzIzLjczNiw2MzUuOTMwMTJhODUuMjk5NjEsODUuMjk5NjEsMCwwLDEtNDAuMTk5NTktNzIuMzk4MzFWNDU5LjEwMkw1ODguNTYsMTU0LjA3ODUzbTIuMjk5OS0zMi4wNDUzOUwyNjIuNTAyNzMsNDUwLjQwNDI1VjU2My41NDU4YzAsNDMuOTYzMSwyNy4wMTM0Nyw4MS45MTg1Myw2NS4yNDc2OCw5OC4xMDE1NEw2MzUuNjQ1MzQsMzUzLjc1MjM5VjI1Ny4zNjUzM2MwLTEuNzg0MTctLjE4MTIyLTMuNTEyNTktLjI3ODgtNS4yNjg4OC4xMzkzNi0yLjk1NS4yMjMtNS45MTAwNy4yMjMtOC44OTNxMC00LjM2OTgyLS4xOTUxNy04LjY3YTE4NS42MTU5MiwxODUuNjE1OTIsMCwwLDAtNDQuNTM0NDctMTEyLjUwMDM3WiIvPjxwYXRoIGQ9Ik00NDkuMDQ2MTksNTYuNjZjLTEwMC4xMjI2NCwwLTE4MS44MzIwOSw3OC44NjU5NC0xODYuMzQ4MywxNzcuODczNDlxLS4xODgxNiw0LjMwNzEtLjE5NTE2LDguNjdjMCwzLjE5Mi4wNjk2Nyw2LjM1NjEuMjM3LDkuNTA2MjktLjA2OTY4LDEuNTYxMTUtLjIzNywzLjA4MDUtLjIzNyw0LjY1NTU3VjQ1MC4zMjA1OEw1OTAuODMyLDEyMS45OTEzMkExODYuMTMyNjcsMTg2LjEzMjY3LDAsMCwwLDQ0OS4wNDYxOSw1Ni42NloiLz48cGF0aCBkPSJNMzY4Ljk1MzYxLDY2OS45OTY2NEg1MjkuMTgwNWM1OC41NTcwNiwwLDEwNi40NjQ4NC00Ny45MDc3NywxMDYuNDY0ODQtMTA2LjQ1MDg4VjM1My4wNDE0OEwzMjcuMjYyNTUsNjYxLjQyNDI3QTEwNS40MzIyNywxMDUuNDMyMjcsMCwwLDAsMzY4Ljk1MzYxLDY2OS45OTY2NFoiLz48L3N2Zz4%3D&logoColor=white)](https://www.crossplane.io/)
[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue)](#license)

</div>

> Pick a template in the Adhar Console, fill in a short form, and get a running, signed, observable service, with no boilerplate and no infra tickets.


## Why

Starting a new service usually means a week of glue work before the first
feature: a build, a registry, an image scan, a signature, manifests, an ingress
route, a database, dashboards, an entry in the catalog. Each template here does
all of that in one step. The generated repository belongs to your team, so you
can customise and maintain it like any other code, and it is already wired to
the platform:

- 🔐 **Secure by default.** Images are built with buildpacks (no Dockerfile),
  scanned with Trivy, given an SBOM, signed with cosign, and checked again by
  Kyverno at admission. If the platform did not sign an image, it does not run.
- 🚀 **Promoted, then progressively delivered.** Every build lands in `dev`.
  Kargo promotes the signed digest to `test` once `dev` is healthy, and to
  `prod` on a manual Release. In each environment Argo Rollouts shifts traffic
  in canary steps.
- 📈 **Observable from the first request.** OpenTelemetry sends traces, metrics
  and logs to Tempo, Mimir and Loki with nothing to configure.
- 🧩 **Backing services on demand.** PostgreSQL, a Valkey cache and Kafka are
  provisioned next to the app, and their connection details reach it as
  environment variables, never as committed secrets.
- 🛡️ **Production-ready from day one.** The form's **Operations** step sets
  lifecycle, tier, SLO, runbook and on-call, and ships alerts, a
  PodDisruptionBudget, optional autoscaling, a k6 load test and automated
  chaos experiments, so the service starts with a scorecard score instead of
  earning one later.
- ⏱️ **Batch jobs as a platform workload.** The batch templates declare a
  `BatchJob` once in Git; the platform runs it on a schedule or on demand,
  restarts a failed run from its last commit, and alerts on failed, late,
  stuck and OOM-killed runs.
- 🌐 **Frontends that editors and translators can change.** The React,
  Angular and TanStack Start apps load their texts from Tolgee, can read
  content from the platform's Strapi CMS, and report real-user monitoring and
  product analytics, all configured at runtime per environment.
- 📚 **Documented and catalogued.** Every app ships with TechDocs (`docs/` and
  `mkdocs.yml`) and registers itself in the Service Catalog with its owner.

## Template catalog

### Applications

Each of these creates its own Gitea repository (source plus a GitOps `deploy/`
tree with `dev`, `test` and `prod` overlays) and an Argo CD Application.

| Template | Stack | Backing services | Highlights |
|---|---|---|---|
| [`springboot-web-service`](templates/springboot-web-service) | Java 25 · Spring Boot 4 · Adhar Kit | Postgres · Valkey · Kafka · Temporal client (each optional) | ⭐ Recommended Java golden path, Keycloak JWT auth, optional in-service batch jobs (clustered Quartz), optional Temporal client (`withTemporal`: start durable workflows as the service), app workflows in `deploy/base/workflows/` with an optional database-check example (`withWorkflows`), `compose.yaml` for local dev |
| [`springboot-batch-service`](templates/springboot-batch-service) | Java 25 · Spring Batch 6 · Adhar Kit · `BatchJob` (`platform.adhar.io/v1alpha1`) | Postgres (always: the JobRepository) · Kafka (optional) | ⭐ Recommended batch golden path: cron or on-demand runs, started from the Console or `adhar batch run`, restart from the last commit, alerts on failed, late, stuck and OOM-killed runs |
| [`springboot-batch-partitioned`](templates/springboot-batch-partitioned) | Java 25 · Spring Batch 6 · Adhar Kit · `BatchJob` (`mode: partitioned`) | Postgres (always: JobRepository + partition channel) | One run over a manager and N worker pods (a Volcano gang, or an Indexed Job), key-range partitions, restarts re-run only unfinished partitions |
| [`springboot-temporal-worker`](templates/springboot-temporal-worker) | Java 25 · Spring Boot 4 · Temporal Java SDK 1.41 · Adhar Kit · `DurableWorker` (`platform.adhar.io/v1alpha1`) | The platform's Temporal (its own namespace per environment) | ⭐ Durable workflow golden path: an order saga with retries, an approval Update, a cancel signal, durable timers and compensation; TLS and a per-worker Keycloak token; replay-tested; optional no-code canvas workflow |
| [`springboot-hexagon-service`](templates/springboot-hexagon-service) | Java 25 · Spring Boot 4 · Adhar Kit | Postgres (optional) | Ports and adapters layout, Keycloak JWT auth |
| [`springboot-gateway-service`](templates/springboot-gateway-service) | Java 25 · Spring Cloud Gateway (WebFlux) · Adhar Kit | Valkey for rate limiting (optional) | API gateway: JWT auth, rate limits, circuit breakers, load shedding |
| [`quarkus-web-service`](templates/quarkus-web-service) | Java 21 · Quarkus 3.33 LTS | Postgres · Valkey · Kafka · Temporal client (each optional) | The Quarkus counterpart of `springboot-web-service`: Keycloak JWT auth (`quarkus-oidc`), clustered Quartz jobs, app workflows (`withWorkflows`), API first from `api/openapi.yaml`, Dev Services and the Quarkus Dev UI (`/q/dev-ui`) for local development |
| [`nodejs-web-service`](templates/nodejs-web-service) | Node.js 24 · TypeScript · Express | Postgres (optional) | |
| [`go-web-service`](templates/go-web-service) | Go 1.25 · net/http | Postgres (optional) | Minimal image, OTel built in |
| [`python-web-service`](templates/python-web-service) | Python · Flask · gunicorn | Postgres (optional) | App workflows in `deploy/base/workflows/` with an optional database-check example (`withWorkflows`) |
| [`function-java-service`](templates/function-java-service) | Java 21 · Function XR (`platform.adhar.io/v1alpha1`) | | Java serverless function workload with Knative scale-to-zero + on-demand autoscaling |
| [`function-nodejs-service`](templates/function-nodejs-service) | Node.js 24 · TypeScript · Function XR (`platform.adhar.io/v1alpha1`) | | Node.js serverless function workload with Knative scale-to-zero + on-demand autoscaling |
| [`function-deno-service`](templates/function-deno-service) | Deno 2 · TypeScript (the image runs it on Node.js 24) · Function XR (`platform.adhar.io/v1alpha1`) | | Deno serverless function workload with Knative scale-to-zero + on-demand autoscaling |
| [`function-go-service`](templates/function-go-service) | Go 1.25 · Function XR (`platform.adhar.io/v1alpha1`) | | Go serverless function workload with Knative scale-to-zero + on-demand autoscaling |
| [`function-python-service`](templates/function-python-service) | Python · Flask · Function XR (`platform.adhar.io/v1alpha1`) | | Python serverless function workload with Knative scale-to-zero + on-demand autoscaling |
| [`tanstack-start-fullstack-app`](templates/tanstack-start-fullstack-app) | TanStack Start · React 19 · TypeScript · Node.js 24 · Adhar UI | Postgres (optional) | Full-stack SSR + server routes; Tolgee, PostHog, Strapi CMS (optional) |
| [`react-spa-app`](templates/react-spa-app) | React 19 · TypeScript · Vite · Adhar UI | | Static SPA served by nginx; Tolgee, PostHog, Strapi CMS (optional) |
| [`angular-spa-app`](templates/angular-spa-app) | Angular 20 · TypeScript · Adhar UI | | Static SPA served by nginx; Tolgee, PostHog, Strapi CMS (optional) |
| [`agent-service`](templates/agent-service) | Python · FastAPI AI agent | | ⭐ Isolated `AgentWorkload`: own namespace, default-deny network, gateway identity limited to the models and tools you list, token budget alerts |

## How it works

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/how-it-works-dark.svg">
  <img src=".github/assets/how-it-works-light.svg" alt="Create, build, promote and run: the Console scaffolds a repo, app-ci builds, scans and signs the image into Harbor, Kargo promotes it from dev to test to prod, and Argo CD, Kyverno and Argo Rollouts run it." width="100%">
</picture>

1. The **platform bootstrap** mirrors this repository into Gitea and registers
   [`catalog-info.yaml`](catalog-info.yaml), a Backstage `Location` that lists
   every template, so all of them appear under **Create**.
2. **Scaffolding** renders the template's `skeleton/` with the form values and
   publishes it to a new Gitea repository. It then creates an Argo CD
   Application for `deploy/`, registers the component in the catalog, and,
   for a template that ships `perf/`, copies it into the Performance Center as
   the service's load test.
3. **Every push** runs the platform's `app-ci` pipeline. The new repository has
   nothing to define.
4. **Kargo** promotes the signed image digest by editing only the `images:`
   block of each overlay in `deploy/envs/`: `dev` on every build, `test`
   automatically once `dev` is healthy, and `prod` only through a manually
   approved Release.
5. **Argo CD** syncs each overlay into the project's namespace for that
   environment. Kyverno admits only the signed image and pins it to the
   verified digest, and Argo Rollouts rolls it out as a canary (25%, 50%,
   100%). Backing-service claims in the same tree are reconciled by
   CloudNativePG and the Crossplane control plane. Functions deploy a
   `Function` and batch jobs a `BatchJob` instead of a Rollout; the control
   plane composes them into Knative services and into CronJobs and run
   templates, and a batch job is verified by its runs rather than by ready
   pods.
6. **In `test`**, for services and frontends, the platform runs the k6 load test against the latency
   target and, if chaos testing is on, a daily series of Litmus faults. Each
   result feeds the service's production-readiness scorecard. Chaos never runs
   in `prod`.

### The secure supply chain

| Stage | Tool | Guarantee |
|---|---|---|
| Build | Cloud Native Buildpacks (kpack) | Reproducible image, no Dockerfile drift |
| Check | gitleaks, Trivy (source + manifests), unit tests | Leaks and vulnerable dependencies fail the build |
| Scan | Trivy (image) + syft SBOM | Enforced severity gate, SBOM attested |
| Sign | cosign | Signs the digest only after every gate passes |
| Admit | Kyverno `verify-supply-chain-images` | Unsigned images never start, including ones applied by hand |
| Promote | Kargo | The digest that passed `dev` is the one that reaches `test` and `prod` |
| Deploy | Argo CD + Argo Rollouts | Git is the source of truth, and a revert is the rollback |

## Spring Boot: pick your backing services

`springboot-web-service` has a **Backing services** step in its form. Every
option is an unticked checkbox, so you only tick what the service needs. Each
one you select adds a manifest to `deploy/`, its dependencies to `pom.xml`,
configuration, sample code and a local container in `compose.yaml`:

| Option | Provisioned by | Injected as | Sample code |
|---|---|---|---|
| **PostgreSQL database** | CloudNativePG `Cluster` with WAL archiving and a daily backup | `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | `GET /db` |
| **Valkey cache** (with a TTL) | Control-plane `Database` claim (`engine: redis`) | `SPRING_DATA_REDIS_URL`, used by **adhar-kit-cache** as the `@Cacheable` store | `GET`/`DELETE /cache/{key}` |
| **Kafka event stream** (topic and partitions) | Control-plane `Messaging` claim (Strimzi KRaft) | `SPRING_KAFKA_BOOTSTRAP_SERVERS` | `POST`/`GET /events` with a `@KafkaListener` |
| **In-service batch jobs** (Quartz) | Adhar Kit's clustered Quartz store and the Spring Batch JobRepository, in schema `batch` of the service's own PostgreSQL (ticking this turns the database on) | The datasource above | `SettlementJobConfiguration`: a weekday `close` run and an `intraday` run every 15 minutes, once across the replicas |

In-service jobs suit small, frequent or business-hours work. Long, heavy or
operator-run jobs belong in a [batch template](#spring-batch-jobs-on-the-batchjob-api).

Both Spring templates also have a **Require authentication (Keycloak JWT)**
checkbox, ticked by default. When it is ticked, every endpoint except
`/actuator/health` and `/actuator/info` needs a bearer token from the platform's
`adhar` realm, checked against the realm's JWKS by Adhar Kit's security module.
When it is unticked, the service is public. Health probes are open either way.

Credentials stay in Secrets that the platform generates. The generated code
contains no hostnames and no passwords, and every setting falls back to the
`localhost` ports in `compose.yaml` for local development.

## API first, Swagger UI and the Dev UI

The HTTP templates are API first: `api/openapi.yaml` is the contract, and the
code follows it rather than the other way round.

| | Spring Boot (web, hexagon) | Quarkus | Spring Cloud Gateway |
|---|---|---|---|
| Code from the contract | `openapi-generator` writes one interface per tag (`io.adhar.service.api`; hexagon: `adapter.in.web.api`) at `mvn compile`; the controllers implement them | the same, as JAX-RS interfaces | none: the operations are routes, not controllers |
| The contract, served | `/openapi.yaml`, copied from `api/openapi.yaml` at build | `/q/openapi`, from `META-INF/openapi.yaml`, nothing scanned | `/openapi.yaml` |
| Swagger UI | `/swagger-ui.html` (springdoc, pointed at the file) | `/q/swagger-ui` | `/swagger-ui.html` |
| Development console | [Arconia Dev UI](https://docs.arconia.io/arconia/latest/dev-ui/) at `/a/dev` under `mvn spring-boot:run` | Quarkus Dev UI at `/q/dev-ui` under `mvn quarkus:dev` | none (WebFlux; the Arconia Dev UI is a Servlet) |

A controller that no longer matches the contract fails the build, and what
Swagger UI shows is what the catalog publishes. The Arconia Dev UI is also in
`springboot-temporal-worker`. It is an optional dependency, so the packaged jar
and the image never carry it, and it answers only requests to localhost. The
batch templates have no web server and so no Dev UI.
[`tests/dev_experience_test.ts`](tests/dev_experience_test.ts) holds every
template to this.

## Spring Cloud Gateway: one front door

`springboot-gateway-service` puts many services behind one reactive gateway
(Spring Cloud Gateway on WebFlux and Reactor Netty). Its form asks for the first
route (a path prefix and an upstream URL) and a **Traffic policy**:

| Protection | Default | Behaviour |
|---|---|---|
| Keycloak JWT | on | Realm roles become `ROLE_<role>`; the caller's identity reaches the upstream as `X-User-ID` / `X-User-Roles`, and spoofed values are removed |
| Rate limit per caller | on, 100/s, burst 200 | Token bucket in a Valkey claim, shared by every replica; `429` over the limit |
| Upstream timeout | 5 s | `504` problem response |
| Load shedding | 2,000 in flight per replica | `503` with `Retry-After` instead of slowing every request down |
| CORS | no origins | Exact allow-list of browser origins |

Every route also runs behind a circuit breaker, a bulkhead and a GET-only retry,
with fallbacks that answer RFC 9457 problems. Autoscaling is on by default.

The gateway uses `adhar-kit-parent` and the kit's framework-neutral modules, not
`adhar-kit-starter`: in Adhar Kit 0.1.0 the starter and the security and logging
modules are built for Spring MVC and cannot run in a reactive application. The
generated `docs/architecture.md` explains what the gateway does instead.

## Spring Batch: jobs on the BatchJob API

`springboot-batch-service` and `springboot-batch-partitioned` generate a
run-to-completion job, not a long-running service. The repository declares one
`BatchJob` (`platform.adhar.io/v1alpha1`) in `deploy/base/batchjob.yaml`, and the
platform composes it in each environment's namespace into:

- a **CronJob** when the job has a schedule (suspended in `dev`, live in `test`
  and `prod`),
- a **run template** (`<name>-run` ConfigMap) that the Console and
  `adhar batch run` start manual runs from, using the same pod spec as the
  schedule,
- the runner's **identity** (ServiceAccount, Role and RoleBinding), and
- a **PrometheusRule**: `BatchRunFailed`, `BatchScheduleMissed`,
  `BatchNoRecentSuccess`, `BatchRunTooLong`, `BatchRunStuckPending` and
  `BatchRunOOMKilled`.

The form's **Job** step sets the execution model (`cron` or `on-demand`), the
cron schedule and its time zone (which is also the zone the business date is
derived in), and the maximum run duration. A run's identity is its business
date plus its parameters, so a scheduled run and a manual run of the same day
are the same Spring Batch instance: a failed night is restarted from its last
commit, not run twice. Operators can pause a job without a commit through the
`adhar.io/batch-hold` annotation.

| | `springboot-batch-service` | `springboot-batch-partitioned` |
|---|---|---|
| Pods per run | One | One manager plus N workers (`workers`, default 2) |
| Runs as | A Kubernetes Job | A Volcano gang where Volcano is installed, otherwise one Indexed Job |
| Sample job | `enterpriseJob`: a chunk job reading a file, a table or a list | `importJob`: the manager splits the input table into `gridSize` key ranges (default 8), and workers process them `chunkSize` rows per transaction (default 500) |
| Restart | From the last committed chunk | Only the partitions that did not finish, each from its last commit |
| Backing services | Its own PostgreSQL (JobRepository), Kafka optional | Its own PostgreSQL (JobRepository and partition channel), so no broker is needed |

Both use `adhar-kit-batch`, which refuses an in-memory JobRepository, and both
ship `compose.yaml` for local runs. They have no HTTP route, so they ship no
`perf/`, no `api/openapi.yaml` and no chaos experiments.

## Durable workflows: a Temporal worker on the DurableWorker API

`springboot-temporal-worker` generates a long-running Temporal worker for work
that lasts minutes to months: approvals, timers, signals and sagas. It follows
the platform's model (design 0029): the repository declares one
`DurableWorker` (`platform.adhar.io/v1alpha1`) in
`deploy/base/durableworker.yaml`, and in each environment's namespace the
platform composes from it:

- the worker's **own Keycloak client** (`temporal-w-<namespace>-<name>`) holding
  `<namespace>:write` and nothing else, and its secret;
- the **connection** the Deployment `envFrom`s (`ADHAR_TEMPORAL_*`: the
  frontend, its TLS name, the Temporal namespace, the task queue, the token
  endpoint);
- a **PodMonitor**, a **PrometheusRule** and an egress policy to the frontend
  and Keycloak.

The worker never chooses its namespace: it polls the Temporal namespace named
after the Kubernetes namespace it runs in. The interpreter's namespace
(`<namespace>.adhar`) is out of its reach, and people hold Temporal read only:
runs are started, signalled and approved through `DurableRun`,
`DurableRunAction` and `DurableApproval` objects created as the person. The
declared `workflowTypes` are the catalogue the Console and the Workflows canvas
offer; `DurableWorkerContractTest` keeps them equal to the code.

| | |
|---|---|
| Sample workflow | `OrderFulfilment`: reserve, approve at or above a threshold (`approveOrder` Update, self-approval refused), charge, cooling-off timer (`cancelOrder` signal), ship; compensation in reverse on failure or cancellation |
| Connection | `adhar-kit-temporal`: the `ADHAR_TEMPORAL_*` environment, TLS against the platform's CA, the worker's Keycloak token, readiness, graceful shutdown, search attributes; `AdharDurableWorkflows` to start a canvas workflow as the service |
| Tests | `TestWorkflowEnvironment` unit tests with time skipping; `@AdharTemporalTest` for the whole worker; a replay test over recorded histories (`HistoryReplayer`); integration tests against a real Temporal server, including one configured as the platform's (TLS, JWT `permissions`, audience `temporal`) |
| No-code path | optional `deploy/base/workflows/fulfilment-smoke.yaml`: a `DurableWorkflow` in Argo's DAG vocabulary that the platform's interpreter runs, calling the worker's workflow |
| Local | `compose.yaml` runs Temporal's development server and UI |

It needs the platform's `temporal` package, which is off by default; the
generated `docs/operations.md` says how to turn it on. There is no HTTP route,
so it ships no `perf/`, `api/openapi.yaml` or chaos experiments.

## Frontend apps: texts, content and telemetry

`react-spa-app`, `angular-spa-app` and `tanstack-start-fullstack-app` share
three opt-in integrations. Each one is configured at runtime from an optional
Secret in the environment's namespace, so the one image promoted from `dev` to
`prod` uses each environment's own settings, and an app without the Secret
starts and works without the feature.

| Form step | Default | What the app gets | Configured by |
|---|---|---|---|
| **Localisation** (Tolgee) | on | Texts in `src/i18n/<language>.json`, served at `/i18n/<language>.json` from Tolgee with the built-in files as the fallback; a language switcher | Secret `<app>-tolgee` (`api-url`, `project-id`, read-only `api-key`) |
| **Analytics** (PostHog) | on | Product analytics through `/ingest` on the app's own origin, with Do Not Track and an opt-out respected. Grafana Faro real-user monitoring is always on. | Secret `<app>-posthog` (`api-key`, `host`) |
| **Content** (Strapi) | off | Strapi's REST API at `/cms/` and its media at `/uploads/`, read-only; a home-page section listing the latest entries of one content type, in the current language | Secret `<app>-strapi` (`api-token`, optional `api-url`) |

### Content from Strapi

The platform runs one shared **Strapi** CMS in `adhar-system`. Opt in with
**Content from Strapi** in the form and name the collection type to show
(`articles` by default). The app is then wired to it with nothing to configure
in code:

- **Server-side proxy.** The browser calls `/cms/<path>` on the app's own origin.
  nginx (the SPAs) or the app's Node server (TanStack Start) forwards it to
  Strapi's `/api/<path>` at `http://strapi.adhar-system.svc.cluster.local:1337`
  and adds the API token there. The token never reaches the browser. Strapi's
  public address is behind the platform's single sign-on, so a browser could
  not call it directly anyway.
- **Read-only by construction.** Only GET passes. Strapi's `users`,
  `users-permissions`, `auth`, `connect` and `upload` endpoints are refused
  whatever the token allows, because the CMS is shared by every app.
- **Language-aware.** Entries are requested in the language the app is shown
  in, and fall back to the default locale for content types that are not
  localised.
- **Failure-tolerant.** A missing token shows a setup hint (`X-Cms: off`), an
  empty collection says how to publish the first entry, and a Strapi outage
  costs the section, never the page.
- **Tested.** Playwright covers every state of the page. The proxy is tested in
  a real nginx against a stand-in Strapi (SPAs) or with unit tests (TanStack
  Start).

**One manual step today.** Nothing on the platform issues Strapi API tokens yet.
Per environment, create a **Read-only** token in Strapi (*Settings → API
Tokens*), or a **Custom** one limited to `find`/`findOne` on the app's content
types, and store it:

```sh
kubectl -n <env> create secret generic <app>-strapi --from-literal=api-token=<token>
```

The app picks it up on its next restart. Each generated app's README and
`docs/` cover setup, local development and troubleshooting.

## Every template: the Operations step

All templates end with an **Operations** step. Its answers land in
`catalog-info.yaml` and the deploy manifests, which is what on-call and the
scorecard read. Which fields it has depends on the kind of workload:

| Field | Default | Where it goes | Services, frontends, agent | Functions | Batch jobs |
|---|---|---|---|---|---|
| Lifecycle | `experimental` | Catalog `spec.lifecycle` | ✓ | ✓ | ✓ |
| Tier | `standard` | `adhar.io/tier`, sets alert severity | ✓ | ✓ | ✓ |
| Documentation, runbook, on-call | empty | Catalog annotations and links | ✓ | ✓ | ✓ |
| Availability SLO | `99.9` | `adhar.io/slo`, the target alerts are tuned against | ✓ | ✓ | |
| Latency target (p95) | `500` ms | k6 thresholds and the Performance Center gate | ✓ | | |
| Load-test path | readiness probe | The endpoint `perf/load.ts` calls | ✓ | | |
| Automated chaos testing | on | Daily Litmus faults in `test` (`pod-delete`, `pod-network-latency`, `pod-cpu-hog` by default) | ✓ | | |
| Alerts | on | Services: `PrometheusRule` for restarts, unavailable pods and 5xx. Batch: the `BatchJob`'s alerts on failed, late, stuck and OOM-killed runs | ✓ | | ✓ |
| PodDisruptionBudget | on | Keeps one replica through drains and upgrades | ✓ | | |
| Autoscale on CPU | off | `HorizontalPodAutoscaler` at 70% CPU, up to the maximum replicas | ✓ | | |

Functions scale on demand through Knative, including to zero, so they have no
PDB or HPA to choose.

Services, frontends and the agent also take optional **custom hostnames**. The
service always answers on `<name>.<environment>.<platform domain>`, and the
extra hostnames are added to the `prod` route.

## Repository layout

```text
adhar-templates/
├── catalog-info.yaml          # Backstage Location: registers every template
├── org.yaml                   # owner groups the templates and OwnerPicker use
└── templates/
    └── <name>/
        ├── template.yaml      # the form (parameters) + scaffolder steps
        └── skeleton/          # rendered into the new app's repository
            ├── catalog-info.yaml   # the new component's catalog entry (+ its API entity)
            ├── api/openapi.yaml    # the HTTP contract the API entity publishes (services, functions)
            ├── mkdocs.yml, docs/   # TechDocs: overview, architecture, operations
            ├── perf/               # k6 load test + Performance Center gate
            ├── <app source>
            ├── preview/            # what a pull request labelled `preview` deploys (web templates)
            ├── compose.yaml        # local dependencies (Spring Boot web, gateway and batch templates)
            ├── .devcontainer/      # development container: toolchain, platform tools, app-ci's gates
            ├── .vscode/            # extensions.json: VS Code / code-server extensions
            ├── .idea/              # externalDependencies.xml: IntelliJ IDEA plugins
            └── deploy/             # GitOps tree Argo CD syncs
                ├── base/
                │   ├── kustomization.yaml
                │   ├── rollout.yaml    # Argo Rollout (canary) of the signed image
                │   │                   #   (function.yaml in functions, batchjob.yaml in batch jobs)
                │   ├── service.yaml
                │   ├── httproute.yaml  # Gateway API route
                │   ├── alerts.yaml     # PrometheusRule      (if enabled)
                │   ├── pdb.yaml        # PodDisruptionBudget (if enabled)
                │   ├── hpa.yaml        # autoscaler          (if enabled)
                │   ├── database.yaml   # CloudNativePG cluster   (if requested)
                │   ├── cache.yaml      # Valkey claim            (if requested)
                │   └── kafka.yaml      # Kafka claim + topics    (if requested)
                └── envs/
                    ├── dev/            # namespace, image digest, hostnames
                    ├── test/           # 2 replicas, so chaos tests measure resilience
                    └── prod/           # 2 replicas, promoted by Release only
```

## Authoring a template

1. Copy the closest existing template under `templates/`.
2. Edit `template.yaml`: set `metadata.name`, `title`, `description` and `tags`,
   then add form `parameters` and pass them to `fetch:template` as `values`.
3. In `skeleton/`, reference values as `${{ values.name }}` and use
   `{%- if values.flag %} … {%- endif %}` for optional pieces. Wrap a whole
   manifest in a condition, as `deploy/base/database.yaml` does, so it renders
   empty when the option is off, or list it conditionally in
   `deploy/base/kustomization.yaml`, as `pdb.yaml` and `hpa.yaml` are.
4. Add the template to `targets` in [`catalog-info.yaml`](catalog-info.yaml).
5. Follow these conventions:
   - **Leave `hostname` and the `*HostnamesJson` values as local fallbacks.**
     The Console and CLI replace them with the cluster's real base domain
     before rendering.
   - **Keep the Operations step** and pass its values to `fetch:template`, or
     the alerts, PDB, HPA and SLO never reach the skeleton.
   - **Never edit `images:` in the overlays by hand.** Kargo owns that block,
     so put environment differences in `patches:`.
   - **Commit no secrets.** Reference Secrets by name from `deploy/base/rollout.yaml`.
   - **Set probes, requests and limits** on every container, with probe
     timeouts above one second. The scorecard checks for all of them.
   - **Ship `docs/`** that explain the generated service rather than the
     template.
   - **Declare the HTTP interface.** A service with an HTTPRoute, and every
     function, ships `api/openapi.yaml` — the paths the skeleton actually
     serves, probes included — and publishes it from `catalog-info.yaml` as a
     `kind: API` entity named `<name>-api` that the Component `providesApis`.
     The Console registers it under Design → API & Spec when the application
     is created; `tests/` refuses a template that serves HTTP without one.
   - **Write TypeScript, not JavaScript** — the application, its tests, dev-server
     proxies, end-to-end helpers and the k6 test `perf/load.ts` alike. A script
     Node runs directly (`node e2e/serve.ts`, `node server.ts`) keeps to
     TypeScript Node can erase — no `enum`, `namespace` or parameter properties —
     because Node 24 strips the types itself; k6 1.x does the same for
     `perf/load.ts` (the platform runs `grafana/k6:1.3.0`, and the Performance
     Center mounts the script as `script.ts`: under a `.js` name k6 rejects the
     types). **The one exception among files** is Karate's
     `src/test/resources/karate-config.js` in the JVM templates
     (`springboot-web-service`, `springboot-hexagon-service`,
     `springboot-gateway-service`, `quarkus-web-service`): Karate loads exactly
     that file name from the test classpath and evaluates it with its own
     JavaScript engine, which has no TypeScript support, so it stays JavaScript.
     (The SPAs' `index.html` also keeps two small inline scripts — the theme
     applied before first paint and the reload-once guard for a bundle that
     fails to load — because they must run before any bundle does.)

## Template standards

Every template — a directory under `templates/` with a `template.yaml`,
including any added later — gives the
repository it generates a development container and an editor setup that work
the moment the folder opens, in VS Code, IntelliJ IDEA, code-server and with
the `devcontainer` CLI. [`tests/`](tests/README.md) refuses a template that
does not.

| In `skeleton/` | What it is |
|---|---|
| `.devcontainer/devcontainer.json` | What is specific to the stack: the toolchain image, Dev Container Features, the clients for the backing services the form enabled, forwarded ports, the OpenTelemetry environment, VS Code extensions and settings, IntelliJ plugins |
| `.devcontainer/Dockerfile`, `post-create.sh`, `app-ci.sh`, `README.md` | **Byte-identical in every template.** What no Feature can install (app-ci's own trivy and gitleaks, the `adhar` CLI for the container's architecture, the kustomize Argo CD renders with); a post-create step that checks the toolchain and fetches dependencies without ever failing the container; app-ci's gates, runnable before a push; the developer's guide |
| `.devcontainer/compose.yaml` | Only beside a `compose.yaml`: runs those services in the container's network |
| `.vscode/extensions.json` | The same extensions, as recommendations (`unwantedRecommendations` for the `-` entries) |
| `.idea/externalDependencies.xml` | The same IntelliJ plugins, which IntelliJ IDEA asks to install when the project opens |

1. **The toolchain is the repository's.** `build.args.BASE_IMAGE` is the
   official Dev Containers image for the version the repository declares,
   read where app-ci's `detect-toolchain` and the buildpack build read it:
   project.toml `BP_*_VERSION` first, then `.java-version`/`.nvmrc`/
   `package.json` `engines.node`/`go.mod`/`.python-version`/the POM, then
   app-ci's default. Change the version in the repository and the image tag
   together.
2. **One image family per stack**, chosen by the test runner app-ci picks:

   | Stack | Templates | `BASE_IMAGE` | Extensions | IntelliJ plugins |
   |---|---|---|---|---|
   | Java | Spring Boot (web, hexagon, gateway, batch, batch partitioned), Quarkus, Java function | `devcontainers/java:3-<jdk>-trixie` + Maven 3.9 | Extension Pack for Java (Lombok support built in), XML; Spring Boot Tools + Dashboard; Quarkus | Maven; Spring Boot + Lombok; Quarkus |
   | TypeScript | Node.js service and function, React, Angular, TanStack Start | `devcontainers/typescript-node:5-<node>-trixie` + `tsx` | ESLint, Prettier (only with a config), Pretty TypeScript Errors; Tailwind CSS, Playwright, Angular Language Service for the frontends | JavaScript and TypeScript, Node.js, Prettier; Tailwind CSS, Vite, Angular |
   | Deno | Deno function | the Node.js image the function runs on + the Deno feature | Deno | JavaScript and TypeScript, Node.js, Deno |
   | Python | Python service, agent, Python function | `devcontainers/python:3-<x.y>-trixie` + uv, Ruff | Python, Python Debugger, Ruff, basedpyright (Pylance is excluded: not on Open VSX, and it fights basedpyright) | Python, Ruff |
   | Go | Go service and function | `devcontainers/go:2-<x.y>-trixie` + gopls | Go | Go |
   | Every stack | | `kubectl`, `helm`, `kustomize`, `adhar`, `trivy`, `gitleaks` | GitLens, Container Tools, Kubernetes, YAML (Kubernetes schema on `deploy/`), EditorConfig, OpenAPI, SonarQube for IDE, Error Lens, REST Client | Kubernetes, Docker, YAML, EditorConfig, SonarQube for IDE, OpenAPI Specifications, HTTP Client |

   TypeScript projects point the editor at their own TypeScript
   (`typescript.tsdk`), not the image's global `tsc`.
3. **Every id is verified where it is installed from.** VS Code extensions
   must be on the VS Code Marketplace **and** on Open VSX, which code-server
   installs from; IntelliJ plugins on the JetBrains Marketplace. They are
   recorded in [`tests/editor-ids.json`](tests/editor-ids.json); `deno task
   test:net` re-checks them.
4. **The host's Docker engine only where the tests need one** (Testcontainers,
   `compose.yaml`), through `docker-outside-of-docker`, never Docker-in-Docker,
   and always with `TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal` plus
   `--add-host=host.docker.internal:host-gateway`: without them Testcontainers
   dials the container network's gateway, where Docker Desktop publishes
   nothing, and every integration test fails.
5. **Non-root**, OpenTelemetry pointed at the platform's collector as
   `deployment.environment=local`, the application's port and its debugger's
   port forwarded, `postCreateCommand: bash .devcontainer/post-create.sh`.
6. **Only template syntax the scaffolders render** in these files:
   `${{ values.<key> }}` and `{% if %}`…`{% endif %}`, nothing else — not even a
   brace followed by `#` in a shell script. A file they cannot render is left
   out of the new repository without a word.
7. **Nothing here may be git-ignored.** A skeleton's `.gitignore` applies to
   this repository too: ignore `.idea/*` and re-include
   `!.idea/externalDependencies.xml`, never `.idea/` as a whole.

For a new template, copy `.devcontainer/`, `.vscode/` and `.idea/` from the
closest template, set `BASE_IMAGE`, the ports and `CLIENT_PACKAGES` (each
client inside the `{% if values.with… %}` of its option), keep the extension
and plugin lists equal in the three files, and run:

```bash
cd tests && deno task test        # add `deno task test:net` when an id changes
```

## Run it locally

The whole chain runs on a local `adhar up` Kind cluster: build, sign, scan,
verify, deploy, and real databases, caches and brokers. Behaviour on the
platform matches behaviour on your laptop, and no cloud account is needed.

**Platform prerequisites** (all enabled in the local profile): the
`supply-chain` package (kpack builder `adhar-builder`, the `adhar-pipeline`
service account, the cosign key and the `verify-supply-chain-images` Kyverno
policy), plus `harbor`, `cnpg`, `kyverno`, `argo-rollouts`, and the Crossplane
control plane for cache, Kafka and other self-service resources, including
the `Function` and `BatchJob` APIs. The partitioned batch job runs as a
Volcano gang where Volcano is installed and as an Indexed Job everywhere else,
so it needs nothing extra locally. Promotion
needs Kargo, and the load and chaos tests need the Performance Center and
Litmus. Strapi is not in the local profile (it is amd64-only and too heavy for
Kind), so a frontend with **Content from Strapi** shows its setup hint locally
unless you point `STRAPI_URL` at a Strapi of your own.

## License

[Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0)
