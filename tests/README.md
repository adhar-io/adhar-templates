# Template tests

The checks that hold every template to the
[template standards](../README.md#template-standards). They need only
[Deno](https://deno.com) 2 and `git`; the first run downloads the four
libraries pinned in `deno.json` (and `deno.lock`) into Deno's cache, never
into this repository.

```bash
cd tests
deno task test        # offline: every template, every check below
deno task test:net    # the editor ids against the VS Code Marketplace, Open VSX and the JetBrains Marketplace
                      # + the kit artifacts the POMs leave versionless against adhar-kit's BOM on GitHub main
ADHAR_KIT_BOM=../../adhar-kit/adhar-kit-bom/pom.xml deno task test:kit   # the same, against a kit checkout
```

Release the kit BEFORE pushing a template that needs a new kit module: the
platform builds `adhar-kit-parent 0.1.0` from adhar-kit's GitHub `main`, so a
versionless dependency it does not manage fails every scaffolded build at POM
resolution (`kit_artifacts_test.ts`; this happened with `adhar-kit-temporal`).

`deno task test` fails when a template:

- has a directory under `templates/` with files but no `template.yaml` (the
  Console and the CLI list a template by its `template.yaml`);
- lacks `.devcontainer/devcontainer.json`, the shared `.devcontainer/` files,
  `.vscode/extensions.json` or `.idea/externalDependencies.xml`, or its copy of
  a shared file differs from the others;
- uses template syntax in those files that the platform's scaffolders cannot
  render (they drop such a file without telling anyone), or a `values.<key>`
  its `template.yaml` does not pass to the skeleton;
- keeps one of them out of git (a skeleton `.gitignore` applies to this
  repository too, and an ignored file never reaches the mirror the scaffolders
  read);
- renders a `devcontainer.json` (form defaults, every option on, every option
  off) that is not valid JSONC against the Dev Container schema
  (`schemas/`, from devcontainers/spec and microsoft/vscode);
- runs a toolchain other than the one the repository declares, read the way
  app-ci's `detect-toolchain` reads it (project.toml `BP_*_VERSION`,
  `.java-version`, `.nvmrc`, `package.json` `engines.node`, `go.mod`,
  `.python-version`, the POM, then app-ci's default), or a container family
  other than the test runner app-ci picks;
- misses the platform's tools, runs as root, sends telemetry elsewhere, does
  not forward the application's port, or installs a backing-service client
  the application was not created with;
- hands the host's Docker engine to an application that does not need one, or
  needs one (Testcontainers, `compose.yaml`) without the
  `TESTCONTAINERS_HOST_OVERRIDE` that lets Testcontainers reach it;
- lets `.devcontainer/compose.yaml` and `compose.yaml` name different services;
- lists different extensions in `devcontainer.json` and
  `.vscode/extensions.json`, or different plugins in `devcontainer.json` and
  `.idea/externalDependencies.xml`, misses the cross-cutting ones or the
  language's own, or uses an id that `editor-ids.json` does not record;
- is a TypeScript project whose editor does not use the project's own
  TypeScript, or whose container has no `tsx`;
- serves HTTP — a `service` Component with a `deploy/base/httproute.yaml`, or
  a `function` — without `api/openapi.yaml`, or without publishing it from
  `catalog-info.yaml` as a `kind: API` entity (`<name>-api`, its
  `definition.$text` naming the file, the same owner and lifecycle as the
  Component, which `providesApis` it), or with a contract that does not render,
  every way, to an OpenAPI 3 document titled after the application and served
  from its host (`api_contract_test.ts`). The Console registers that entity
  under Design → API & Spec when the application is created.
- is of the batch family (the label `adhar.io/workload: batch`, a
  `springboot-batch-*` name or the `batch` tag, as the Console reads it) and
  does not deploy a `BatchJob`: `deploy/base/batchjob.yaml` naming a job bean
  the sources declare, the application's `:latest` Harbor image and the
  `<Database>-app` Secret of its `deploy/base/database.yaml`;
  `deploy/base/kustomizeconfig.yaml` telling kustomize (and so Kargo's
  kustomize-set-image) that a BatchJob keeps its image at
  `spec/parameters/image`; and `deploy/envs/{dev,test,prod}` with the
  namespace, the Kargo-owned `images:` block, the schedule suspended in dev
  and `priority: critical` in prod — or ships a CronJob, Service, HPA, PDB,
  RBAC, PodMonitor or PrometheusRule of its own, which the platform composes
  from the BatchJob (`batch_deploy_test.ts`). An Application syncs the
  kustomize build of `deploy/envs/<env>`, so a batch skeleton with a raw
  CronJob and no overlays deployed nothing while reporting Healthy.
- is a partitioned batch template (`mode: partitioned`; there must be one,
  `springboot-batch-partitioned`) whose `workers` and `gridSize` do not come
  from the form or fall outside the XRD's bounds, whose POM lacks
  `spring-batch-integration` or `spring-integration-jdbc` (every worker pod
  would exit 2), whose job's `RemotePartitioning.manager(…)` names a worker
  step that is not a `@ConditionalOnBatchRole(BatchRole.WORKER)` bean (or
  whose job bean, or a `@StepScope` bean outside that role, is conditional
  the wrong way), that sets `ADHAR_BATCH_*` under the BatchJob's `env`, or
  that has no `PartitionedJobIT` starting its pods through
  `AdharBatchApplication.run`; and a single-pod batch template that sets
  `workers` or `gridSize` (`batch_deploy_test.ts`).
- is `springboot-web-service` and its **In-service batch jobs (Quartz)**
  option (`inServiceBatch`, design 0025 §5.20.9) does not switch the database
  on, bring `adhar-kit-batch` and `spring-boot-starter-quartz`, run the test
  JVMs, `spring-boot:run` and the image (`TZ`) in the scheduler's zone (a
  Quartz `daily` trigger runs in the JVM's zone, and the kit refuses one in
  another), configure the `quartz` engine with a cron and a daily trigger on a
  calendar it defines for the job and parameters the sources declare, grant the
  Rollout's ServiceAccount `create` on ConfigMaps and `get`/`update`/`patch` on
  its `<scheduler-name>-batch-schedules` report, ship the two in-service batch
  alerts for its own pods, and carry a `QuartzRestartIT` that kills a replica
  mid-run; or renders any of it without the option; or when
  `springboot-batch-service`'s docs stop saying when to use the platform path
  and when that option (`in_service_batch_test.ts`).
- is `springboot-web-service` and its **Start durable workflows (Temporal
  client)** option (`withTemporal`, design 0029 §10.3) does not bring
  `adhar-kit-temporal` in client mode with no workers, declare a
  `DurableWorker` with `mode: client` in the base, let the Rollout `envFrom`
  the composed `<name>-temporal` ConfigMap and mount the platform's Temporal CA
  and the `temporal-w-<name>` client secret where that ConfigMap says, or run
  `ApiIT` against the starter's in-process test server; or renders any of it
  without the option (`temporal_client_test.ts`).
- is `springboot-web-service`, `python-web-service` or `quarkus-web-service` and does not list
  `deploy/base/workflows` exactly once in `deploy/base`, or its **Database
  check workflow** option (`withWorkflows`, design 0026 §5.3) renders the
  `<name>-db-migration-check` WorkflowTemplate without the database, names a
  ServiceAccount, reads a Secret other than CloudNativePG's `<name>-db-app`,
  lets the scaffolder consume Argo's `{{inputs.parameters.requiredTables}}`,
  splices a table name into SQL, or stops failing on a missing table, a failed
  Flyway migration or an unreachable database — the script runs against a
  `psql` stand-in (`lib/psql-stub.sh`) (`app_workflows_test.ts`).
- is a Spring skeleton that ships `micrometer-registry-otlp` without
  `spring-boot-opentelemetry`: Spring Boot 4 then never wires the OTLP
  registry and every metric stays in the pod (`otlp_metrics_test.ts`).
- is a Spring Boot template with a Servlet web server (web, hexagon, Temporal
  worker) without `io.arconia:arconia-dev` as a runtime, optional, versioned
  dependency (the image would carry it, or arconia-bom would re-manage what
  the service ships), or a WebFlux or batch template with it; is an API-first
  template (Spring web and hexagon, Quarkus) that does not generate its
  interfaces from `api/openapi.yaml`, has an operation without a tag, or a tag
  whose `<Tag>Api` nothing implements; or shows in Swagger UI anything but the
  committed file (`dev_experience_test.ts`).
- has a `deploy/base/httproute.yaml` and no `preview/kustomization.yaml` (the
  pull-request preview; `agent-service` is the one exception), or whose preview
  deploys what only a lasting environment has (autoscaler, disruption budget,
  alerts, monitors, resilience suite, workflow templates, database backups), sets
  the namespace or image the platform sets, or binds a RoleBinding to the dev
  environment's ServiceAccount (`preview_overlay_test.ts`).

It also runs the shared `app-ci.sh` with stand-ins for `gitleaks` and `trivy`
(`lib/app-ci-gates.sh`) and fails when its scanner gates stop calling them the
way app-ci's `gitleaks-scan` and `source-scan` stages do: the working tree
rather than history, a `gitleaks.toml` config (gitleaks reads the format from
the file name), app-ci's skip list and the `HIGH,CRITICAL` threshold.

`editor-ids.json` is the list of extension and plugin ids a template may use,
with the versions each registry showed when it was last checked.
`deno task test:net` checks every entry again: VS Code extensions must be on
the VS Code Marketplace (VS Code and Dev Containers install from it) **and**
on Open VSX (code-server installs from it, and the two catalogues differ);
IntelliJ plugins must be on the JetBrains Marketplace. Add an id there only
after `deno task test:net` passes with it.

`lib/render.ts` is the template syntax both scaffolders implement — the
Console's `template-render.ts` and the CLI's `cmd/apps/scaffold.go` — and
nothing more.
