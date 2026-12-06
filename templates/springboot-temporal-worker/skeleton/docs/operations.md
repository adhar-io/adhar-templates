# Operations

## Before the first deployment: Temporal must be on

The worker runs only where its Project provisioned Temporal namespaces. The
platform's `temporal` package is OFF by default in both profiles; until it is
on, the DurableWorker reports that its namespace "is not wired for Temporal" and
the pod waits in `ContainerCreating` for the Secret and ConfigMaps it mounts.
A platform engineer enables it once:

```bash
adhar stack export ./stack                 # the stack built into the CLI, to edit
adhar stack enable temporal --stack-dir ./stack
git -C ./stack diff                        # review
ADHAR_STACK_DIR=./stack adhar upgrade      # converge the cluster
```

Every Project then composes a `TemporalNamespace` per environment (label
`adhar.io/temporal-namespace` on the namespace), and the DurableWorker becomes
Ready.

## Starting and acting on runs

| To | Create (as yourself) | Notes |
|---|---|---|
| start an order | `DurableRun` with `spec.workflow: {type: OrderFulfilment, taskQueue: ${{ values.name }}}`, `spec.input: {...}` | the platform starts only types the DurableWorker declares; `status.workflowId` names the run |
| cancel an order | `DurableRunAction` `action: signal`, `run: {scope: code, workflowId}`, `signal: {name: cancelOrder, payload: {reason}}` | ignored once the order ships |
| cancel the run itself | `DurableRunAction` `action: cancel` | compensates, then the run ends cancelled |
| approve or reject | `DurableApproval` `run: {scope: code, workflowId}`, `node: approveOrder`, `decision` | carried to the `approveOrder` Update as `{actor, decision, comment}` (design 0029 §7.6); the validator refuses the order's own submitter. **Not yet delivered by the platform**: until code-first approvals land (phase T4) the interpreter refuses them (`NotSupported`), and an order at or above the threshold waits for its timeout. Keep the threshold above your real order sizes until then, or approve in a canvas workflow before calling the code workflow. |
| smoke-check the worker | `DurableRun` with `spec.definition: {name: ${{ values.name }}-smoke, specHash}` | `specHash` is what `adhar workflow lint -f deploy/base/workflows/fulfilment-smoke.yaml` prints |

`spec.actor` must be exactly you (`kubectl auth whoami -o json` gives it); the
README has a ready-made command. The Console's Workflows view will fill it in
once its Temporal engine ships (design 0029, phase T2).

## Alerts

| Alert | From | Meaning |
|---|---|---|
| `DurableWorkerDown` | the DurableWorker | no pod exposes worker metrics: the task queue is not polled |
| `DurableWorkerTaskFailures` | the DurableWorker | workflow tasks keep failing - usually non-determinism after a code change |
| `ApplicationPodRestarting`, `ApplicationPodsUnavailable` | deploy/base/alerts.yaml | the worker pods |
| `WorkflowRunsFailing` | deploy/base/alerts.yaml | an order could not be fulfilled (after compensation) |
| `WorkflowTasksWaitingForWorkers` | deploy/base/alerts.yaml | tasks wait for a free worker: add replicas |

## Troubleshooting

- **Pod stuck in `ContainerCreating`**: `kubectl describe pod` names the missing
  `adhar-temporal-ca`, `${{ values.name }}-temporal` or `temporal-w-${{ values.name }}`.
  Check `kubectl get durableworker ${{ values.name }}` and that Temporal is on (above).
- **Restarting, log says `PERMISSION_DENIED: Request unauthorized`**: the
  worker's Keycloak client is not registered yet (the keycloak package
  reconciles requests every few minutes, so a first deployment restarts a few
  times) or lost its role. The worker refuses to start rather than run without
  a grant; its token's `permissions` must hold `<namespace>:write`.
- **`Temporal connection refused: …` at startup**: the message names the
  `ADHAR_TEMPORAL_*` variable that is missing or inconsistent.
- **Workflow task failures after a release**: a change to the workflow code that
  in-flight runs cannot replay. Roll back, then reintroduce it behind
  `Workflow.getVersion`; `OrderFulfilmentReplayTest` exists to catch this before
  a release.
