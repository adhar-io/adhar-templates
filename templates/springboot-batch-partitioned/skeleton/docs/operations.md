# Operations

A runbook for `${{ values.name }}`. Every command is a Kubernetes API call made
as you, under your own permissions; `--env dev|test|prod` (or `-n <namespace>`)
chooses the environment. The definition itself (`deploy/base/batchjob.yaml`)
changes only through Git.

## The commands

| To | Run |
| --- | --- |
| See the job: schedule, next run, last run, hold | `adhar batch list`, `adhar batch describe ${{ values.name }}` |
| See its runs | `adhar batch runs ${{ values.name }}` (`--status failed`), `adhar batch logs <run> -f` |
| See how past runs ended | `adhar batch history ${{ values.name }}` |
| Start a run | `adhar batch run ${{ values.name }} -p businessDate=2026-11-03` |
| Stop a run, and continue it | `adhar batch stop <run>`, `adhar batch resume <run>` |
| Run a failed run again | `adhar batch restart <run>` |
| Pause the schedule without a commit | `adhar batch hold ${{ values.name }} --reason "feed late"`, `adhar batch release ${{ values.name }}` |
| Run a range of days | `adhar batch backfill ${{ values.name }} --from 2026-11-01 --to 2026-11-07 --parallel 2` |
| Free a run a dead pod left behind | `adhar batch recover <run>` |
| Give up on a run for good | `adhar batch abandon <run>` |
| See and replay rejected records | `adhar batch dlq ${{ values.name }}`, `adhar batch dlq ${{ values.name }} --replay` |

Add `-o json` to any of them for a script.

## Run it

A run is named `${{ values.name }}-<hash8>` for its identifying parameters
(`businessDate` and `source`), so the same day is the same run whoever starts
it:

- a day that **completed** is not run again: the command shows the existing
  run, and a second pod for it exits 0 (`already-complete`);
- a day that is **still running** is shown, not started twice;
- a day that **failed** is restarted: only the unfinished partitions run, each
  from its last commit.

`adhar batch run ${{ values.name }} -p businessDate=2026-11-03 --wait` follows
the run to its end and exits with the run's exit code: an existing run that
completed is a success with no new run, one still running is waited for, one
that failed is restarted as the next `-r<n>`, and a stopped one is reported as
stopped (exit 4) with a hint to resume. `--follow` streams the logs too.

Each run is one manager pod and ${{ values.workers }} worker pods. test and
prod run on `schedule`; dev suspends it, so a dev run is started by a person.

## Watch a run

`adhar batch runs ${{ values.name }}` lists runs; a run's manager log ends with
the termination summary (status, exit code, outcome and its reason, `read`,
`written`, `skipped`, `deadLettered`, per-partition steps), which the Console
shows too. Each worker logs the partitions it served
(`worker served N partition(s)`). `adhar batch logs <run> --role worker
--index 1` reads one worker.

## Stop, resume, restart

- `adhar batch stop <run>` stops the run: the manager and every worker stop
  at a chunk boundary, and what they committed stays committed.
- `adhar batch resume <run>` (or running the same day again) resumes it: only
  unfinished partitions run, each from its last commit.
- `adhar batch restart <run>` starts a failed run again as `<run>-r1`,
  `-r2`, … with the same identifying parameters; completed partitions are not
  run again.
- A worker stopped on its own (a node drain) stops only its partition; the run
  fails retryable (exit 5) and its retry re-runs that partition.

## A worker died

Nothing to do: the manager fails the dead worker's partition, the run exits 5
and the retry (Volcano's gang restart, or the Indexed Job's next attempt)
re-runs the partitions that did not complete. If the run's retries are spent,
run the day again manually.

## Hold and release

`adhar batch hold ${{ values.name }} --reason "upstream feed is late"` suspends
the schedule without a commit (the annotation `adhar.io/batch-hold` on the
`BatchJob`); the reason is required and is shown on the job and in the Console.
`adhar batch release ${{ values.name }}` puts it back on the clock.

## Backfill

```bash
adhar batch backfill ${{ values.name }} --from 2026-11-01 --to 2026-11-07 --parallel 2
adhar batch backfill ${{ values.name }} --from 2026-11-01 --to 2026-11-07 --wait -o json
```

One run per business date from `--from` to `--to`, both included (at most 366
dates). Each is named for its identity like any run, so a backfill asked for
twice starts only what has not run: a date that completed is left alone, one in
flight is waited for, one that failed is restarted as the next `-r<n>`.

- **`--parallel`** (default 1) is how many runs are in flight at once, and each
  run is a manager and ${{ values.workers }} workers, so size it against the
  environment's quota. The runs
  are created suspended and released in date order while the command waits. It
  ends when the last one is released, or with `--wait` when every run has ended
  (exit 1 when any failed). Interrupted, the rest stay suspended; the same
  command again releases them. Where the job runs on Volcano, every run is
  created at once and the job's queue decides how many start; `--parallel` is
  not applied there.
- **`-p`** gives the other parameters, the same for every date.
- **Every date gets a run**, weekends and holidays included. With a calendar
  (below) a date that is not a business day ends at once, skipped, exit 0.
- A backfill releases only the runs it queued itself (the annotation
  `adhar.io/batch-queued`). A run a person stopped stays stopped until it is
  resumed.

## A run that will not start again: recover and abandon

Both act on the Spring Batch execution in this job's own database. The CLI
does not touch the database: it starts a short ops run of this job's image
(`${{ values.name }}-ops-<verb>-<executionId>`), which does the work with the
job's own credentials. The ops run has this job's shape, so the workers start
too: only the manager acts, and each worker exits 0 at once.

- **`adhar batch recover <run>`**: for an execution a dead pod left `STARTED`
  (a lost node, an OOM kill) and that a new run of that day still reports as a
  duplicate (exit 0). Recovering marks it `FAILED`, so the day can be run or
  restarted. A run that is still active is refused, because its pod may be
  alive: stop it first.
- **`adhar batch abandon <run>`**: for a failed or stopped execution that must
  never be restarted. It becomes `ABANDONED`, and a run with the same
  parameters then exits 6: run the work under new parameters.

Both take the execution from the run's summary; a run that lost its pod wrote
none, so name it with `--execution <id>`. `--wait` waits for the ops run and
exits with its code; asking again with `--wait` retries a failed one as
`-r<n>`.

An execution whose pod may still hold it is refused (exit 2, `owner-alive`).
Other refusals exit 2 with the reason in the summary: `unknown-execution`,
`other-job`, `completed`, `running`.

There is no `adhar batch status` command. `adhar batch describe` and
`adhar batch runs` show the state of the job and of each run.

## Records the job refuses (the dead-letter queue)

A record the processor refuses (`InvalidRecordException`) is skipped and
written, with its reason, to `batch.ADHAR_BATCH_DEAD_LETTER` in this job's
database; the run completes. More than `batch.skip-limit` in one partition
fails the run, not retryable (exit 3): fix the input, then run the day again —
the failed partition restarts.

```bash
adhar batch dlq ${{ values.name }} --env prod                 # dead-lettered items per execution
adhar batch dlq ${{ values.name }} --replay --wait            # replay every execution listed
adhar batch dlq ${{ values.name }} --replay --execution 412   # replay one
```

`adhar batch dlq` counts what the runs reported about themselves: the summaries
of the runs the cluster still holds, and the platform's batch events for older
ones. The records themselves stay in this job's database.

`--replay` starts one ops run per execution
(`${{ values.name }}-ops-dlq-replay-<executionId>`). It sends only that
execution's unreplayed records through their step's processor and writer again,
each in its own transaction, and marks each one replayed (`REPLAYED_AT`).

- **Each rejected record is written once.** A record that a failed run and its
  restart both dead-lettered is two rows for one record. The replay writes it
  once, marks the other row replayed and counts it under `duplicates`.
- **The replay exits 0** (`replayed`, or `nothing-to-replay`) when nothing is
  left, and **3** (`rejected`) while any record remains: one that failed again,
  one skipped while it was being read (there is no item to replay), or one
  whose step the replay cannot drive (a writer that is an `ItemStream` or was
  set through `customize(...)`, or a step name two steps share). Fix the cause,
  then ask again with `--wait`, which retries the replay as `-r<n>`.
- Dead letters are never deleted by retention (below).

## Calendars

Name a business calendar and scheduled runs follow it:

```yaml
# deploy/base/batchjob.yaml, under spec.parameters
schedule:
  cron: "0 2 * * *"
  timeZone: UTC
  calendar: weekdays
```

A calendar is a ConfigMap labelled `adhar.io/batch-calendar: "true"` that holds
a `calendar.yaml` (`name`, `timeZone`, `weekendDays`, `holidays`,
`businessDays`), looked up in the job's namespace and then in the platform's,
which ships `weekdays`. A date is a business day when it is in `businessDays`,
or is neither a `weekendDays` day nor in `holidays`.

- **On a day that is not a business day the run still starts, and exits 0**:
  outcome `skipped`, reason `calendar`. That applies to runs started by the
  schedule, by a dependency and by a backfill. A run a person starts
  (`adhar batch run`, a restart) is never skipped.
- **A calendar file that is missing or invalid exits 2**, reason
  `calendar-file`, and is not retried. Fix the ConfigMap.
- **A calendar that cannot be found** suspends the schedule: the `BatchJob`
  reports `PrerequisitesReady=False`, reason `CalendarUnresolvable`.

## Dependencies

```yaml
# deploy/base/batchjob.yaml, under spec.parameters
dependsOn:
  - batchJob: ledger-close          # in this namespace unless `namespace:` says otherwise
```

Once every job listed has a succeeded run for a business date, the platform
starts this job once for that date (trigger `dependency`, parameter
`businessDate`). `sameBusinessDate: false` on an entry waits only for that
job's latest run to have succeeded. A job cannot depend on itself, and it needs
a `businessDate` parameter, which this one has. It works from the runs in the
cluster, so it needs no event bus.

## Control totals

A step can check its own counts when it ends:

```java
steps.<InputRecord, Record>chunk("importStep")
        .reader(reader).processor(processor).writer(writer)
        .controlTotals(ControlTotals.balanced()                       // every record read is accounted for
                .expectRead(step -> step.getExecutionContext().getLong("trailer.records")))
        .build();
```

`balanced()` requires every record read to be written, filtered or skipped;
`expectRead` and `expectWritten` compare against a number the job knows, such
as a trailer's record count. Each partition is checked on its own totals, and
they cover the whole day, across restarts. A
mismatch fails the run, not retryable: **exit 3**, reason `control-totals`,
with the mismatch in the run's summary. Find the cause (a short file, a record
lost between read and write) before running the day again. The sample job
declares none.

## The restart guard

A restart resumes by step name. If a new image renamed or removed a step that
the failed run already ran, the restart would resume into the wrong steps, so
the runner refuses it: **exit 2**, reason `definition-changed`, naming the
missing steps and both image digests. Nothing is changed. Then either:

- restart on the image that ran it (promote the fix after the day completes);
- `adhar batch abandon <run>` and run the work under new parameters; or
- set `adhar.batch.restart.definition-check=warn` in `application.properties`
  to log the difference and restart anyway.

Adding a step, or changing what a step does, does not trip the guard. Renaming
the worker step does: a restart finds each partition by that name, and would
otherwise run every partition again, the completed ones too.

## Retention

After every completed run the runner cleans this job's Spring Batch metadata:
it deletes job instances whose last activity is older than
`ADHAR_BATCH_RETENTION_DAYS`, keeping the newest
`ADHAR_BATCH_RETENTION_KEEP_LAST`, always the newest failed or stopped one (the
next restart resumes it), and anything still running. The platform sets both
on every run, 90 days and 30 instances unless the job says otherwise:

```yaml
# deploy/base/batchjob.yaml, under spec.parameters
retention:
  days: 30
  keepLast: 10
```

A cleanup that fails is logged and counted
(`adhar.batch.housekeeping{result=failed}`) and never changes the run's exit
code. Dead letters stay. Do not set the two variables under `env`: the platform
owns them.

## Exit codes

| Exit | Meaning | Reasons you will see | Retried |
| --- | --- | --- | --- |
| 0 | completed, or skipped | `already-complete`, a duplicate run, `calendar` | — |
| 1 | the JVM or the Spring context failed before the run | | yes |
| 2 | invalid request | a bad parameter, an unknown job, `calendar-file`, `definition-changed`, `owner-alive` | no |
| 3 | failed, not retryable | skip limit in a partition, `control-totals`, `rejected` (a replay) | no |
| 4 | stopped on request | | no |
| 5 | failed, retryable | including a partition whose worker died or was stopped | yes: only unfinished partitions run again |
| 6 / 7 | abandoned / repository state unknown | | no |
| 137 / 143 | killed (OOM / SIGTERM) | | yes, unless it was an eviction or drain |

## In the Console

**Develop → Batch** shows the same job and offers the same actions, each behind
the same permission check.

| View | Shows |
| --- | --- |
| **Jobs** | Every `BatchJob`: schedule, next and last run, held, not ready. A job opens with Overview, Parameters, Runs, History, Alerts, Delivery and Configuration, and the actions **Run now**, **Backfill**, **Hold** / **Release** |
| **Runs** | Every run: status, trigger, actor, business date, exit code. A run opens with Overview (the summary and per-partition step counts), Pods & logs (the manager and each worker), Events and Metrics, and the actions **Stop**, **Resume**, **Restart** |
| **Tonight** | The next 24 hours (start, business date, the calendar's verdict, expected end), the dependency chains, the dead-letter queue with **Replay**, and the calendars |
| **History** | How past runs ended, from the platform's batch events and the run-summary archive |

Recover and abandon are CLI commands.

## Not available

- **Remote chunking** (`mode: chunked`). Adhar Kit has no remote-chunking
  runtime: a run that asks for it exits 2 (`unsupported-distribution`). This
  job spreads its work by partitioning the input instead; keep
  `mode: partitioned`.
- **Lineage.** Adhar Kit emits no OpenLineage events, so setting `lineage` on
  the `BatchJob` records nothing: the run logs once that the variables are
  ignored, and runs as usual.

## Sizing

- **More throughput**: raise `workers` (each is one more pod of `resources`,
  so the gang must fit the environment's quota and queue) and keep `gridSize`
  a few times `workers`.
- **OOM-killed pods** (exit 137, `BatchRunOOMKilled`): raise
  `resources.memory`, or lower `adhar.batch.chunk.size`.
- **The run outgrows its deadline**: the manager stops waiting five minutes
  before the pod's deadline and fails the run retryable; more workers, or a
  longer `timeouts.activeDeadlineSeconds`.
