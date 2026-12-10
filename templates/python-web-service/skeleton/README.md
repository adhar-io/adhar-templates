# ${{ values.name }}

${{ values.description }}

A Python (Flask) service scaffolded by Adhar. It ships through the platform's
**secure software supply chain** and deploys with **progressive delivery**:

```
git push → kpack/Tekton build → Harbor → trivy scan → cosign sign
        → kyverno verifies the signature → ArgoCD → Argo Rollouts (canary)
```

Traces, metrics and logs are exported via OpenTelemetry (OTLP) to the platform
collector and land in Tempo, Mimir and Loki — no wiring required.

## Endpoints

| Path | Purpose |
|---|---|
| `/` | Service info |
| `/healthz` | Liveness/readiness probe |
{%- if values.withDatabase %}
| `/db` | Checks the PostgreSQL connection |
{%- endif %}

The contract is `api/openapi.yaml`, registered in the catalog as
`${{ values.name }}-api` (the Console lists it under Design → API & Spec).
Change a route and the file together.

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

## Layout

```
.
├── app.py               # the app
├── api/openapi.yaml     # the HTTP contract, published in the catalog
├── requirements.txt
└── deploy/              # GitOps tree — ArgoCD syncs this
    ├── rollout.yaml        # Argo Rollout (canary) of the SIGNED image
    ├── service.yaml
    ├── httproute.yaml      # https://${{ values.hostname }}:8443
{%- if values.withDatabase %}
    ├── database.yaml       # CloudNativePG Postgres + connection secret
{%- endif %}
    └── workflows/          # Argo Workflows definitions, promoted with the image
```

## Local development

Runs entirely on your `adhar up` Kind cluster — build, scan, sign, verify,
deploy, and a real database, no cloud account needed.

```sh
# Every push to main runs the platform pipeline (app-ci): tests, secret and
# dependency scans, build, image scan, SBOM, signature, attestation, verify,
# then a GitOps writeback that rolls the canary. Watch it:
tkn -n adhar-system pipelinerun logs -f --last

# Watch the canary roll out:
kubectl -n adhar-system argo rollouts get rollout ${{ values.name }} --watch
```

Access: `https://${{ values.hostname }}:8443`
