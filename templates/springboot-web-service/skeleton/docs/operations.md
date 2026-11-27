# Operations

A runbook for `${{ values.name }}`. Everything here is read-only unless it says
otherwise.

## Is it up?

| Question | Where to look |
| --- | --- |
| Is it serving? | https://${{ values.hostname }} |
| Is the rollout healthy? | Service Catalog → `${{ values.name }}` → **Deployment** |
| What is it doing? | Service Catalog → `${{ values.name }}` → **Metrics** |
| Why did it change? | The repo's commit history — every deploy is a commit |

## A rollout is stuck

Argo Rollouts pauses rather than completing a bad canary, which looks like
"stuck" and is usually correct behaviour: it is telling you the new version is
not passing.

1. Check the **Metrics** tab for the canary's error rate and latency against the
   stable pods.
2. If the new version is bad, roll back by reverting the commit. Reverting is the
   rollback — there is no separate rollback button, because the cluster follows
   git.
3. If the new version is fine and the analysis is wrong, fix the analysis
   template rather than forcing the promotion; a gate that cries wolf gets
   ignored the next time it is right.

## Pods will not start

Read the reason before changing anything — the three common causes need opposite
responses:

| Symptom | Likely cause | What to do |
| --- | --- | --- |
| `ImagePullBackOff` | the image is not signed, or the node cannot reach the registry | check the build succeeded and the signature verified |
| `CrashLoopBackOff` | the process exits on start | read the logs; this is almost always configuration, not the platform |
| `CreateContainerConfigError` | a referenced Secret does not exist yet | on a first deploy, wait — the database/cache Secret appears once provisioning finishes; otherwise check the claim in `deploy/` |
| `401` on every request | no or invalid bearer token | expected when authentication is on — send a JWT from the `adhar` realm |
| `Running` but not `Ready` | readiness probe failing | the pod is getting no traffic; check the probe path and timeout |
| `OOMKilled` | memory limit below actual need | raise the limit in `deploy/rollout.yaml`; do not lower the request to compensate |

## Changing configuration

Configuration lives in `deploy/rollout.yaml` as environment variables, and
changing it is a commit like any other. Two rules:

- **No secrets in git.** A credential belongs in a Secret referenced by name.
  The platform's policy engine reports plaintext secrets, and a commit is
  forever even after a revert.
- **`kubectl edit` does not stick.** Argo CD self-heals, so an edit made by hand
  is reverted on the next sync — usually within a minute, which is long enough to
  convince you it worked. Change the repo.

## Scaling

Replica count is `${{ values.replicas }}` in `deploy/rollout.yaml`. Raise it
there. If the pods then sit `Pending`, the cluster is out of capacity rather than
the manifest being wrong, and the platform's node autoscaler will add a node —
watch the **Deployment** tab rather than re-applying.

{%- if values.inServiceBatch %}
## In-service batch jobs

The jobs in `src/main/java/io/adhar/service/batch/` run inside this service, on
Adhar Kit's clustered Quartz scheduler, not as platform `BatchJob`s.

| Question | Where to look |
| --- | --- |
| What is scheduled, when does it fire next? | Console → Develop → Batch, or `adhar batch schedules -n <namespace>`: both read the `${{ values.name }}-batch-schedules` ConfigMap |
| What did a run do? | the service's logs, filtered by `batch.run` (the run's name) |
| Is the scheduler healthy? | `adhar_batch_scheduler_fires_total` and `adhar_batch_scheduler_next_fire_seconds` on the **Metrics** tab |

- **`BatchInServiceRunFailed`.** A fire could not start its run, or a run ended
  FAILED. Read the run's log lines first. A failed run is restarted from its
  last commit at its trigger's next fire, so a transient cause heals itself; a
  bad payment is skipped and kept in `batch.adhar_batch_dead_letter`.
- **`BatchInServiceScheduleStalled`.** A trigger is more than ten minutes past
  its next fire: no replica is acquiring triggers (the database is unreachable,
  or no replica is up), or one run is holding its job long past its next slot.
- **Run, stop and restart buttons** do not apply: the Console's batch actions
  act on Kubernetes objects, and an in-service run is not one. To run a day
  again, call `BatchTriggers.fireNow` from the service's own code; a day that
  COMPLETED stays completed (its identity is the business date and cycle).
- **The schedule view is empty** while every write of the report fails, which
  the scheduler counts (`adhar_batch_scheduler_report_failures_total`): the
  service's ServiceAccount lacks the Role in `deploy/base/rbac.yaml`.

### What the platform's batch operations cover here

`adhar batch` and the Console's Batch actions act on a platform `BatchJob` and
its runs. An in-service run is neither, so of the platform's batch operations
only the schedule view applies:

| Operation | For these jobs |
| --- | --- |
| `adhar batch schedules`, Console → Develop → Batch → Jobs | yes, read-only |
| `adhar batch run`, `stop`, `resume`, `restart`, `hold`, `release` | no. From the service's own code: `BatchTriggers.fireNow` / `fireAt` start a run, and the kit's `BatchOperator` bean offers `stop`, `restart`, `abandon` and `recover` |
| `adhar batch backfill` | no. Call `BatchTriggers.fireNow` once per business date; a date that completed is not run again |
| `adhar batch abandon`, `recover` | no (they start a run of a `BatchJob`'s own pod). Another replica picks up a run whose replica died |
| `adhar batch dlq --replay` | no. The refused payments stay in `batch.adhar_batch_dead_letter` for you to read and correct |
| `dependsOn` | no. It is a field of a `BatchJob` |

- **Calendars** work differently from a `BatchJob`. There, a run on a day that
  is not a business day starts and exits 0 as `skipped` (`calendar`). Here a
  trigger on the `weekdays` calendar never fires on an excluded day at all. A
  trigger and its calendar must share one time zone, or the service does not
  start. If you move the calendar to a mounted `calendar.yaml`
  (`adhar.batch.quartz.calendars.weekdays.file`), it is re-read every five
  minutes, and a broken edit keeps the previous version and is counted
  (`adhar_batch_scheduler_calendar_failures_total`).
- **Retention and the restart guard** belong to the runner of a `BatchJob`
  pod. Nothing here deletes old Spring Batch metadata from schema `batch`, and
  a restart after a release that renamed or removed a step is not refused
  (`definition-changed`): let a failed day finish before you ship such a
  change.
- **Control totals** are part of the step, so they work here too: a step built
  with `.controlTotals(...)` fails its run on a mismatch, which raises
  `BatchInServiceRunFailed`.
- **Not available:** remote chunking and lineage. Adhar Kit has no
  remote-chunking runtime and emits no OpenLineage events.

A job that operators must run, stop, restart, hold or backfill belongs in a
platform `BatchJob` (the `springboot-batch-service` template).

{%- endif %}
## Improving the scorecard

The platform grades this service on signals it can see for itself. The ones most
often missing on a fresh repo:

- **Probes** — both readiness and liveness, with timeouts above one second.
- **Requests and limits** — set on every container.
- **A pinned image tag** — `:latest` is scored as a failure because it makes a
  rollback meaningless.
- **Backup coverage** — for a stateful service, a schedule that actually exists.

Service Catalog → `${{ values.name }}` → **Scorecard** lists what passed and
what did not, with its own history so you can see whether a change helped.
