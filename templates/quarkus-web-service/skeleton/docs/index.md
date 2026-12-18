# ${{ values.name }}

${{ values.description }}

A **Quarkus (JAX-RS)** service scaffolded from the Adhar `quarkus-web-service` golden path.

## What you got

| Thing | Where |
| --- | --- |
| Application source | `pom.xml` — the build; resources live under `src/main/java` and implement the interfaces generated from `api/openapi.yaml`. |
| Kubernetes manifests | `deploy/` — Service, HTTPRoute, Argo Rollout, PodMonitor, ServiceAccount, and a manifest for each backing service |
| Build | the platform `app-ci` pipeline, on every push — nothing to define here |
| Its HTTP interface | `api/openapi.yaml`, in the catalog as `${{ values.name }}-api`, served at `/q/openapi` with Swagger UI at `/q/swagger-ui` |
| Catalog entry | `catalog-info.yaml` — what the Service Catalog reads |
| These docs | `docs/` + `mkdocs.yml` |

Your service is at **https://${{ values.hostname }}** once the first rollout
completes, and its repository is
`${{ values.gitOwner }}/${{ values.repoName }}`.

!!! note "Database"
    This service was scaffolded {% if values.withDatabase %}**with**{% else %}**without**{% endif %} a
    managed PostgreSQL cluster.
{%- if values.withDatabase %}
    `deploy/base/database.yaml` declares a CloudNativePG `Cluster` and the
    connection arrives in the container as `QUARKUS_DATASOURCE_JDBC_URL`,
    `_USERNAME` and `_PASSWORD`. Nothing in the application holds a password:
    the credential is a Secret CloudNativePG generates and rotates, and it is
    referenced by name.
{%- else %}
    To add one later, re-scaffold with **PostgreSQL database** ticked, or copy
    `deploy/base/database.yaml` from the template, add `quarkus-jdbc-postgresql`
    and `quarkus-agroal`, and add the `QUARKUS_DATASOURCE_*` environment
    variables to `deploy/base/rollout.yaml`.
{%- endif %}

## Run it locally

Requires JDK 21+, Maven 3.9+ and a Docker engine — or open the repository in
its development container (`.devcontainer/`), which has all three.

```bash
mvn quarkus:dev
```

It listens on port `${{ values.port }}`, the same port the container exposes,
so what you see locally is what the cluster runs. Quarkus **Dev Services**
start every backing service the application was created with in a container
(nothing to install or configure), and the **Dev UI** is at
http://localhost:${{ values.port }}/q/dev-ui: the configuration, the CDI beans,
the REST endpoints, health, Swagger UI, and a panel for each extension —
{% if values.withAuth %}OpenID Connect (log in to the Dev Services Keycloak as `alice`/`alice` and
call the API with the token), {% endif %}{% if values.withDatabase %}the datasource, {% endif %}{% if values.inServiceBatch %}the Quartz scheduler, {% endif %}{% if values.withCache %}the caches, {% endif %}{% if values.withKafka %}Kafka, {% endif %}and the
Dev Services' own connection settings. The development container forwards the
port, so these URLs open from the host's browser too.

Tests:

```bash
mvn test      # unit tests
mvn verify    # + the Karate API tests against the packaged app (Dev Services)
```

## Ship a change

There is no separate deploy step, and that is the point:

```
git push  →  build + scan + sign  →  Argo CD  →  Argo Rollouts (canary)
```

Pushing to `main` triggers the platform's `app-ci` pipeline: unit tests, a secret
scan and a dependency scan run beside the buildpacks build; the image is scanned,
its SBOM attested, signed with the platform's cosign key and verified — and it is
admitted only if that signature verifies — an unsigned image is
rejected at admission, not at review time. Argo CD then syncs `deploy/` and Argo
Rollouts shifts traffic gradually.

See [Operations](operations.md) for what to do when a rollout does not go to plan.

## Who owns this

`${{ values.owner }}`. Ownership is declared in `catalog-info.yaml` and is what
the Service Catalog, the scorecards and the on-call routing all read — so keep it
current when the team changes.
