# ${{ values.name }}

${{ values.description }}

A Spring Boot service in **hexagonal (ports & adapters)** architecture,
pre-configured with **Adhar Kit** and shipped through Adhar's secure supply
chain (build → scan → sign → verify → Argo Rollouts).

## Architecture

```
adapter/in/web ──▶ port/in (GreetingUseCase) ──▶ application (GreetingService)
                                                        │
                                                        ▼
                                             port/out (GreetingRepository)
                                                        ▲
                              adapter/out/persistence ──┘
                              (InMemory  ·  Jdbc when a DB is provisioned)
```

The domain (`domain/model`, `domain/port`) has **zero framework dependencies**;
web and persistence are swappable adapters behind ports. Provisioning a database
swaps the outbound adapter from in-memory to JDBC (`@Primary`) with no change to
the domain or use case.

```
src/main/java/io/adhar/service/
├── domain/
│   ├── model/Greeting.java
│   └── port/{in/GreetingUseCase, out/GreetingRepository}.java
├── application/GreetingService.java
└── adapter/
    ├── in/web/GreetingController.java   # implements in/web/api, generated from api/openapi.yaml
    └── out/persistence/{InMemory,Jdbc}GreetingRepository.java
```

## Endpoints

{% if values.withAuth -%}
Every endpoint except `/`, the actuator and the API documentation
(`/openapi.yaml`, `/swagger-ui.html`) requires a bearer JWT from the platform's
Keycloak realm `adhar` (`Authorization: Bearer <token>`).
{%- else -%}
Every endpoint is public. See `application.properties` to require a Keycloak JWT.
{%- endif %}

| Method | Path | Purpose |
|---|---|---|
| GET | `/` | Service info |
| GET | `/actuator/health/liveness`, `/readiness` | Kubernetes probes |
| POST | `/greet?name=…` | Create a greeting |
| GET | `/greetings` | List greetings |
| GET | `/openapi.yaml` | The contract, `api/openapi.yaml`, as committed |
| GET | `/swagger-ui.html` | Swagger UI on that contract; "Try it out" calls this instance |

### API first

The contract is `api/openapi.yaml`, registered in the catalog as
`${{ values.name }}-api` (the Console lists it under Design → API & Spec), and
the inbound web adapter follows it:

1. Change the operation in `api/openapi.yaml` (give a new operation a `tags:`
   entry, which names its interface).
2. `mvn compile` regenerates `adapter/in/web/api` (`ServiceApi`, `GreetingsApi`
   and the models) under `target/generated-sources/openapi`. Nothing
   generated is committed, and it stays in the adapter: the domain never sees
   an API model.
3. Implement the interface in the adapter, mapping to and from the domain. An
   adapter that no longer matches the contract does not compile.

Swagger UI at `/swagger-ui.html` shows the committed file (served at
`/openapi.yaml`); the Karate tests check the running service against it.

## Local development

```sh
mvn -s settings.xml spring-boot:run
```

While it runs, the **Arconia Dev UI** at <http://localhost:8080/a/dev> shows the
configuration properties and where each value came from, the loggers (change a
level live), the log stream and the auto-configurations in effect. It answers
only requests to localhost and is never in the image (an optional
dependency the packaged jar leaves out). Swagger UI is at
<http://localhost:8080/swagger-ui.html>.

Observability (OTLP traces + metrics), Adhar Kit config, and the platform Nexus
(Maven) are wired exactly as in `springboot-web-service`.
