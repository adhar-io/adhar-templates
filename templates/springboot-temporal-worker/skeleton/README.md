# ${{ values.name }}

${{ values.description }}

A durable workflow service on Adhar's Temporal, generated from the
`springboot-temporal-worker` template: a Spring Boot worker (Adhar Kit with
`adhar-kit-temporal`, the Temporal Java SDK 1.41) running a sample
**order-fulfilment saga**. It shows
every Temporal building block you are likely to need:

| What | Where |
|---|---|
| Activities with a retry policy, and business failures that are never retried | `OrderActivities`, `OrderFulfilmentWorkflowImpl.STEP` |
| A **saga**: each step that succeeded is undone when a later one fails | `Saga` in `OrderFulfilmentWorkflowImpl` |
| An **approval Update** with a validator (refuses self-approval) | `approveOrder` |
| A **signal** (`cancelOrder`) and a **query** (`status`) | `OrderFulfilmentWorkflow` |
| **Durable timers**: an approval timeout and a cooling-off period | `Workflow.await(Duration, …)` |
| Configuration read safely from workflow code | the `currentPolicy` local activity |

The sample backends (`InMemoryFulfilmentBackends`) keep stock, payments and
shipments in memory, so the worker runs end to end with nothing else deployed.
Replace them with clients of your own systems; keep each call idempotent.

## Run it locally

```bash
docker compose up -d          # Temporal's development server on :7233, its UI on :8233
mvn spring-boot:run           # the worker, polling task queue ${{ values.name }}
```

Then drive it with the Temporal CLI inside the compose service:

```bash
t() { docker compose exec temporal temporal "$@"; }
t workflow start --type OrderFulfilment --task-queue ${{ values.name }} --workflow-id order-1 \
  --input '{"orderId":"A-1","customerId":"c-1","sku":"BOOK-1","quantity":2,"amount":2500}'
t workflow query  --workflow-id order-1 --name status
t workflow update execute --workflow-id order-1 --name approveOrder \
  --input '{"actor":{"username":"oidc:bob"},"decision":"approve","comment":"ok"}'
t workflow signal --workflow-id order-1 --name cancelOrder --input '{"reason":"changed my mind"}'
```

Open <http://localhost:8233> to watch each run's history. Locally you hold
Temporal *write* yourself; on the platform nobody does (see below).

While the worker runs, the **Arconia Dev UI** at <http://localhost:8080/a/dev>
shows its configuration properties and where each value came from (the
`spring.temporal.*` and `adhar.temporal.*` settings in effect), the loggers
(raise `io.temporal` to DEBUG live), the log stream and the auto-configurations.
It answers only requests to localhost and is never in the image: the
dependency is optional, so the packaged jar leaves it out.

## Tests

`mvn verify` runs what app-ci runs:

| Test | Proves |
|---|---|
| `OrderFulfilmentWorkflowTest` | the saga on Temporal's time-skipping test server: approvals, rejections, the 72-hour timeout, cancellation, compensation order, retries |
| `OrderFulfilmentReplayTest` | recorded runs (`src/test/resources/histories`, through the kit's `HistoryReplayer`) still replay on the current code: a change that would break a run in flight fails the build |
| `DurableWorkerContractTest` | `deploy/base/durableworker.yaml` declares exactly the workflow types, signals and Updates the code implements |
| `OrderActivitiesImplTest`, `WorkerApplicationTest` | idempotent activities; the Spring wiring, readiness and metrics (`@AdharTemporalTest`: the in-process server, the platform's connection off) |
| `DevServerIT` | the worker against a real Temporal server (Testcontainers), and the metrics `deploy/base/alerts.yaml` reads |
| `PlatformAuthIT` | the worker against a server configured as the platform's, through `adhar-kit-temporal`: TLS, a Keycloak token whose `permissions` claim grants `<namespace>:write` and nothing else, the `AdharApplication` search attribute on its runs; no reach into the interpreter's `<namespace>.adhar`; read-only and token-less calls refused |

## On the platform

`deploy/base/durableworker.yaml` declares the worker. In each environment the
platform composes its Keycloak client (`temporal-w-<namespace>-${{ values.name }}`,
`<namespace>:write` only), its credential, the `ADHAR_TEMPORAL_*` environment
(`ConfigMap ${{ values.name }}-temporal`), a PodMonitor, alerts and an egress
policy. The worker polls the Temporal namespace named after its Kubernetes
namespace; it never chooses one. It needs the platform's `temporal` package -
see [docs/operations.md](docs/operations.md).

**People never call Temporal directly.** Every action is a Kubernetes object
created as you, checked by the platform's admission policy (its `actor` must be
you), and carried out by the platform:

```bash
NS=dev
WHO=$(kubectl auth whoami -o json)
ACTOR=$(echo "$WHO" | jq -c '{username: .status.userInfo.username, groups: .status.userInfo.groups}')
kubectl -n $NS create -f - <<EOF
apiVersion: workflows.adhar.io/v1alpha1
kind: DurableRun
metadata: {generateName: order-}
spec:
  actor: $ACTOR
  workflow: {type: OrderFulfilment, taskQueue: ${{ values.name }}}
  input: {orderId: A-1, customerId: c-1, sku: BOOK-1, quantity: 2, amount: 250}
EOF
kubectl -n $NS get durableruns           # status.workflowId once the platform started it
```

An order at or above the approval threshold waits for an approval. Someone
other than the person who started it approves it - the workflow's validator
refuses its submitter, and the refusal's reason lands on the object's status:

```bash
WID=$(kubectl -n $NS get durablerun <the run> -o jsonpath='{.status.workflowId}')
kubectl -n $NS create -f - <<EOF
apiVersion: workflows.adhar.io/v1alpha1
kind: DurableApproval
metadata: {generateName: approve-}
spec:
  actor: $ACTOR
  run: {scope: code, workflowId: $WID}
  node: approveOrder
  decision: approve
  comment: checked with the customer
EOF
kubectl -n $NS get durableapprovals -o custom-columns=NAME:.metadata.name,PHASE:.status.phase,REASON:.status.reason,MESSAGE:.status.message
```

Cancel an order with a `DurableRunAction` (`action: signal`, `run: {scope: code,
workflowId: …}`, `signal: {name: cancelOrder, payload: {reason: …}}`). The
Console's Workflows view will fill the actor in for you once its Temporal
engine ships (design 0029, phase T2). The no-code
`deploy/base/workflows/fulfilment-smoke.yaml` (if you chose it) runs the saga
through the platform's interpreter: start it with a `DurableRun` naming it
(`spec.definition: {name: ${{ values.name }}-smoke, specHash: <from adhar workflow lint>}`).

The service can start a canvas workflow itself, as its own ServiceAccount:
`AdharDurableWorkflows.start("<definition>", Map.of(...))` (from
`adhar-kit-temporal`) reads the definition, computes its spec hash and creates
the `DurableRun`. Grant the Role commented in `deploy/base/rbac.yaml` first.

## Changing the workflow

Workflow code is replayed. A change to `OrderFulfilmentWorkflowImpl` must keep
every run in flight on its path: guard it with `Workflow.getVersion`. The replay
test tells you when you forgot. Activities, the backends and configuration can
change freely.
