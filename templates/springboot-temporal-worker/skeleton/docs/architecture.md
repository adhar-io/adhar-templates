# Architecture

## Two Temporal namespaces per environment

The platform gives every Kubernetes namespace a project owns two Temporal
namespaces (design 0029, D-36):

| Temporal namespace | Who writes it | What runs there |
|---|---|---|
| `<namespace>` (e.g. `dev`) | this worker's own Keycloak client, and nobody else of yours | `OrderFulfilment` runs: the code in this repository |
| `<namespace>.adhar` | only the platform's interpreter | no-code `DurableWorkflow` runs drawn on the Workflows canvas |

People hold Temporal **read** wherever they hold Kubernetes `view`, and never
write. Starting, approving, signalling and cancelling are Kubernetes objects
(`DurableRun`, `DurableApproval`, `DurableRunAction`) created as the person and
carried out by the platform, so the API server's audit log says who did what.

## How the worker connects

```
deploy/base/durableworker.yaml ──► DurableWorker (platform.adhar.io)
                                    │ composes, in this namespace:
                                    ├─ Secret temporal-w-${{ values.name }}   (client secret, minted once)
                                    ├─ ConfigMap ${{ values.name }}-temporal  (ADHAR_TEMPORAL_*)
                                    ├─ PodMonitor / PrometheusRule / egress policy
                                    └─ a request for Keycloak client temporal-w-<namespace>-${{ values.name }}
                                       holding `<namespace>:write` only
Deployment ${{ values.name }} ── envFrom ConfigMap, mounts Secret + ConfigMap adhar-temporal-ca
   │
   │ gRPC + TLS (verified against the platform's CA, server name temporal-frontend.adhar-system.svc)
   │ authorization: Bearer <client_credentials token, 5 min, refreshed a minute early>
   ▼
temporal-frontend.adhar-system:7233 ── authorises on the token's `permissions` claim, audience `temporal`
```

The connection is `adhar-kit-temporal`, not code in this service: it maps the
`ADHAR_TEMPORAL_*` environment onto Temporal's Spring Boot starter, refuses a
configuration that would send the token in clear text or trust an unverified
frontend, puts TLS (the platform's CA, the frontend's server name) and the
worker's Keycloak token (`client_credentials`, refreshed a minute before it
expires) on the client the starter builds, stamps the `AdharApplication` and
`AdharEnvironment` search attributes on the runs the service starts, reports
readiness as the `temporal` health indicator and, on shutdown, stops polling
before giving running tasks `adhar.temporal.shutdown-timeout` to finish.
`PlatformAuthIT` runs all of it against a Temporal server configured as the
platform's.

## The saga

```
reserveInventory ──► [amount ≥ threshold] wait for approveOrder (timer: approval timeout)
        │                     │ reject / timeout ──► releaseInventory ──► REJECTED
        ▼                     ▼ approve
chargePayment ──► cooling-off timer ── cancelOrder ──► refundPayment, releaseInventory ──► CANCELLED
        │                     ▼
        │               shipOrder ──► COMPLETED
        └─ PaymentDeclined / OutOfStock ──► compensate ──► run FAILED (OrderFailed)
```

Activities are retried with backoff (ten attempts); a business refusal is not
retried. Compensations are retried without an attempt limit for a day, in a
scope a cancellation of the run cannot interrupt. The business rules (threshold,
timeout, cooling-off) are read once per run through a local activity, so they
are part of the run's history and a later change applies only to new runs.

## The no-code path

`deploy/base/workflows/fulfilment-smoke.yaml` is a `DurableWorkflow`: Argo's DAG
vocabulary under the platform's own kind. The platform's interpreter runs it in
`<namespace>.adhar`; its `workflow:` task starts `OrderFulfilment` in
`<namespace>` - only a type this worker's DurableWorker declares - and waits for
it. It is written in the vocabulary of the Console's Workflows canvas, which
opens it once the canvas's Temporal engine ships (design 0029, phase T3);
until then edit it in Git and check it with `adhar workflow lint`. Approvals,
timers, HTTP calls and containers can be added the same way.
