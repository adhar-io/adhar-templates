# Architecture

## Request path

```
client → Cilium Gateway (TLS) → HTTPRoute ${{ values.hostname }} → Service ${{ values.name }} → pod :${{ values.port }}
```

`deploy/base/httproute.yaml` attaches to the platform's shared Gateway. The hostname
is the one thing in that file worth reading carefully — it is what makes the
service reachable, and it must stay under the platform's base domain for the
wildcard certificate to cover it.

The process serves HTTP directly on `${{ values.port }}`. There is no sidecar
proxy in front of it inside the pod; TLS terminates at the platform Gateway.

## Deployment shape

`deploy/base/rollout.yaml` is an Argo **Rollout**, not a Deployment. The difference
matters when something is wrong: a Rollout can pause with old and new pods both
serving, so a bad version is caught by real traffic on a small share of requests
rather than by a full replacement.

- Replicas: `${{ values.replicas }}`
- Strategy: canary, with traffic shifted in steps
- Probes: readiness gates the Service endpoints; liveness restarts a wedged process.
  Both call `/healthz`, which checks nothing but the process: a backing service
  that is down shows on `/q/health/ready` and in the alerts, rather than taking
  every replica out of the Service at once.
- Identity: its own ServiceAccount (`deploy/base/rbac.yaml`), with no API token
  mounted — the service calls no Kubernetes API.

## The API contract

`api/openapi.yaml` is the contract, and the code follows it rather than the
other way round. The build generates JAX-RS interfaces and models from it
(`openapi-generator-maven-plugin`, `jaxrs-spec`, interface only), the resource
classes implement those interfaces — a resource that drifts from the contract
does not compile — and SmallRye OpenAPI serves the same file at `/q/openapi`
(code scanning off), with Swagger UI at `/q/swagger-ui`. The catalog publishes
it as `${{ values.name }}-api`.

!!! warning "Probe timeouts"
    Never set a probe `timeoutSeconds` to `1`. A loaded node needs more than a
    second to answer, and the kubelet will kill a healthy pod — this has
    happened on this platform and cost a database 29 restarts before anyone
    looked at the probe rather than the process.

## Supply chain

The platform's `app-ci` pipeline runs on every push to `main` (a Gitea webhook;
nothing to define in this repository). The chain is:

1. **Build** — Cloud Native Buildpacks produce the image; there is no Dockerfile
   to keep current. Beside it, in parallel: the unit tests, a secret scan
   (gitleaks) and a dependency + manifest scan (trivy) of the source.
2. **Scan** — Trivy scans the built image and fails the run on the severities
   the platform enforces; syft writes its SBOM.
3. **Sign** — cosign signs the digest only once every gate above passed, then
   attests the SBOM to it.
4. **Verify** — the pipeline verifies its own signature and attestation, and a
   Kyverno policy checks the signature again at admission. An image the
   platform did not build and sign does not start.
5. **Deploy** — the verified image tag is written back to `deploy/` and Argo CD
   rolls the canary.

Because verification is at admission, the guarantee holds for anything that
tries to run in the cluster, including an image someone applies by hand.


## Authentication

{% if values.withAuth -%}
quarkus-oidc accepts a bearer JWT from the platform's Keycloak realm `adhar`
(`QUARKUS_OIDC_AUTH_SERVER_URL` in the Rollout), verified against the realm's
signing keys. `application.properties` lists the paths that stay open — the
landing page, `/healthz`, `/q/health*`, `/q/metrics`, `/q/openapi` and
`/q/swagger-ui` — and every other path requires a token. In `quarkus dev` and
the tests, Dev Services start a Keycloak instead.
{%- else -%}
Every endpoint is public. To require a Keycloak JWT, add `quarkus-oidc`, set
`QUARKUS_OIDC_AUTH_SERVER_URL` in `deploy/base/rollout.yaml` to
`http://keycloak.adhar-system.svc.cluster.local:8080/realms/adhar`, and give
`application.properties` the `quarkus.http.auth.permission.*` policies the
template writes when the option is ticked.
{%- endif %}
{%- if values.withDatabase %}

### Database

`deploy/base/database.yaml` declares a CloudNativePG `Cluster`. CloudNativePG —
not this repository — owns the credential: it generates the password, publishes
it as a Secret, and rotates it. The application reads
`QUARKUS_DATASOURCE_JDBC_URL`, `_USERNAME` and `_PASSWORD` from the environment
and never sees a literal password.

Two consequences worth knowing:

- **Do not commit a connection string.** If you find yourself wanting to, the
  environment variable is missing from `deploy/base/rollout.yaml`, not from the
  Secret.
- **Backups are the platform's, not yours.** The cluster is covered by the
  platform's backup schedule; the scorecard's backup-coverage signal reads that,
  which is why a stateful service with no schedule scores lower.
{%- endif %}

## Observability

Traces go over OTLP to the platform's collector (quarkus-opentelemetry), and so
do metrics (Micrometer's OTLP registry). The same metrics are served in the
Prometheus format at `/q/metrics`, which `deploy/base/podmonitor.yaml` has the
platform's Prometheus scrape: request rate, status codes and the
`http_server_requests_seconds` histogram the dashboard draws p50/p95 from.
Logs go to stdout, which Loki collects.

The Service Catalog's **Metrics** tab queries this workload by name, so keep
`catalog-info.yaml`'s name matching the workload name — that join is what makes
the tab show your service rather than nothing.
