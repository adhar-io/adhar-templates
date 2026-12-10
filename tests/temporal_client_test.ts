/**
 * The Temporal client option of `springboot-web-service` (design 0029 §10.3, T4-T2).
 *
 * `withTemporal` makes the service a Temporal CLIENT: it starts, signals and queries durable workflows
 * a worker runs, and runs none itself. Ticked, every piece must be there, and each one missing fails
 * somewhere nobody looks first:
 *
 *   adhar-kit-temporal          the platform's connection (TLS against its CA, the service's own
 *                               Keycloak token); the bare starter would connect in plain text, unsigned
 *   client mode, no workers     a client that polls takes tasks it has no code for
 *   the DurableWorker           mode: client; without it there is no credential and no ADHAR_TEMPORAL_*
 *   envFrom + both mounts       the ConfigMap the DurableWorker composes, the CA and the client secret
 *                               at the paths the composed environment names
 *   a test server in ApiIT      the API tests need a Temporal; the starter's in-process one
 *
 * Unticked, none of it renders.
 */
import { assert, assertEquals } from '@std/assert'
import { parse as parseYaml, parseAll as parseYamlAll } from '@std/yaml'
import { renderContent, type Values } from './lib/render.ts'
import { read, type Template, templates, valueKeys, valuesFor } from './lib/templates.ts'

// deno-lint-ignore no-explicit-any
type Doc = Record<string, any>

const WEB = templates().find((t) => t.id === 'springboot-web-service') as Template

function values(withTemporal: boolean): Values {
  return valuesFor(WEB, 'defaults', 'demo-app', { withTemporal })
}

function render(rel: string, v: Values): string {
  return renderContent(read(`${WEB.skeleton}/${rel}`), v)
}

function properties(v: Values): Record<string, string> {
  const out: Record<string, string> = {}
  for (const line of render('src/main/resources/application.properties', v).split('\n')) {
    const m = line.match(/^\s*([^#!\s][^=]*?)\s*=\s*(.*)$/)
    if (m) out[m[1]] = m[2].trim()
  }
  return out
}

function rollout(v: Values): Doc {
  return (parseYamlAll(render('deploy/base/rollout.yaml', v)) as Doc[]).find((d) => d?.kind === 'Rollout') as Doc
}

Deno.test('withTemporal is a form option the skeleton receives, off by default', () => {
  assert(valueKeys(WEB).has('withTemporal'), 'fetch:template must pass withTemporal to the skeleton')
  assertEquals(values(false).withTemporal, false)
  assertEquals(valuesFor(WEB, 'defaults').withTemporal, false, 'off unless asked for')
})

Deno.test('withTemporal: adhar-kit-temporal, as a client that starts no worker', () => {
  const pom = render('pom.xml', values(true))
  assert(/<artifactId>adhar-kit-temporal<\/artifactId>/.test(pom), 'adhar-kit-temporal')
  assert(!/<artifactId>temporal-spring-boot-starter<\/artifactId>/.test(pom), 'the kit, never the bare starter')
  const props = properties(values(true))
  assertEquals(props['adhar.temporal.mode'], 'client')
  assertEquals(props['spring.temporal.start-workers'], 'false')
  assertEquals(props['spring.temporal.connection.target'], '${ADHAR_TEMPORAL_ADDRESS:localhost:7233}')
  assertEquals(props['spring.temporal.namespace'], '${ADHAR_TEMPORAL_NAMESPACE:default}')
})

Deno.test('withTemporal: a DurableWorker in client mode, deployed by the base', () => {
  const v = values(true)
  const kustomization = parseYaml(render('deploy/base/kustomization.yaml', v)) as Doc
  assert(kustomization.resources.includes('durableworker.yaml'), 'deploy/base/kustomization.yaml lists durableworker.yaml')
  const dw = parseYaml(render('deploy/base/durableworker.yaml', v)) as Doc
  assertEquals(dw.kind, 'DurableWorker')
  assertEquals(dw.apiVersion, 'platform.adhar.io/v1alpha1')
  assertEquals(dw.spec.parameters, { application: 'demo-app', mode: 'client' })
  assertEquals(dw.metadata.annotations['argocd.argoproj.io/sync-wave'], '-1', 'before the Rollout that mounts what it composes')
})

Deno.test('withTemporal: the Rollout reads the composed connection, CA and client secret', () => {
  const spec = rollout(values(true)).spec.template.spec
  const app = spec.containers.find((c: Doc) => c.name === 'app')
  assertEquals(app.envFrom, [{ configMapRef: { name: 'demo-app-temporal' } }])
  // The paths ConfigMap <name>-temporal names (ADHAR_TEMPORAL_CA_FILE, ..._OIDC_CLIENT_SECRET_FILE).
  const mounts = Object.fromEntries(app.volumeMounts.map((m: Doc) => [m.name, m.mountPath]))
  assertEquals(mounts, { 'temporal-ca': '/etc/adhar/temporal-ca', 'temporal-client': '/etc/adhar/temporal-client' })
  const volumes = Object.fromEntries(spec.volumes.map((vol: Doc) => [vol.name, vol]))
  assertEquals(volumes['temporal-ca'].configMap.name, 'adhar-temporal-ca')
  assertEquals(volumes['temporal-client'].secret.secretName, 'temporal-w-demo-app')
  assertEquals(volumes['temporal-client'].secret.items, [{ key: 'clientSecret', path: 'clientSecret' }])
})

Deno.test('withTemporal: the API tests run the client against the in-process test server', () => {
  assert(render('src/test/java/io/adhar/service/ApiIT.java', values(true)).includes('spring.temporal.test-server.enabled=true'))
  assert(/<artifactId>temporal-testing<\/artifactId>/.test(render('pom.xml', values(true))), 'temporal-testing for the test server')
})

Deno.test('unticked, nothing Temporal renders', () => {
  const v = values(false)
  assert(!/temporal/i.test(render('pom.xml', v)), 'pom.xml')
  assert(!/temporal/i.test(render('src/main/resources/application.properties', v)), 'application.properties')
  assertEquals(render('deploy/base/durableworker.yaml', v).trim(), '', 'durableworker.yaml renders empty')
  assert(!(parseYaml(render('deploy/base/kustomization.yaml', v)) as Doc).resources.includes('durableworker.yaml'))
  const spec = rollout(v).spec.template.spec
  assertEquals(spec.volumes, undefined)
  assertEquals(spec.containers[0].envFrom, undefined)
  assert(!render('src/test/java/io/adhar/service/ApiIT.java', v).includes('temporal'), 'ApiIT')
  assert(!/^\s+temporal:/m.test(render('compose.yaml', v)), 'compose.yaml')
})
