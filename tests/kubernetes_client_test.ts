/**
 * Every Spring template that brings in the kit's Kubernetes integration manages
 * the Kubernetes Java client at the Kubernetes 1.38 models.
 *
 * adhar-kit-starter → adhar-kit-kubernetes → spring-cloud-kubernetes 5.1.0, which
 * manages io.kubernetes:client-java* 27.0.1. The 1.38 apiserver sets a new probe
 * field, `httpGet.protocol: HTTP1`, on every pod, and the 27.x models refuse any
 * field they were not generated with. spring-cloud-kubernetes reads the service's
 * own pod at startup, so a freshly scaffolded service crash-looped on a 1.38
 * cluster (DigitalOcean, 2026-12-17, transaction-service: ProgressDeadlineExceeded)
 * with
 *
 *   IllegalArgumentException: The field `protocol` in the JSON string is not
 *   defined in the `V1HTTPGetAction` properties
 *
 * All five artifacts must move: the models live in client-java-api, and the
 * scaffold that pinned only client-java still resolved them at 27.0.1.
 * The kit's own guard is adhar-kit-kubernetes KubernetesApiModelVersionTest.
 */
import { assertEquals } from '@std/assert'
import { filesUnder, read, TEMPLATES } from './lib/templates.ts'
import { versionlessDependencies } from './kit_artifacts_test.ts'

/** The first client-java release generated from the Kubernetes 1.38 API. */
const MIN_MAJOR = 28

export const CLIENT_ARTIFACTS = [
  'client-java',
  'client-java-api',
  'client-java-api-fluent',
  'client-java-extended',
  'client-java-proto',
]

/** Kit modules whose dependency tree reaches spring-cloud-kubernetes' native client. */
const BRINGS_THE_CLIENT = new Set(['adhar-kit-starter', 'adhar-kit-kubernetes'])

function tag(block: string, name: string): string | undefined {
  return block.match(new RegExp(`<${name}>\\s*([^<]+?)\\s*</${name}>`))?.[1]
}

/** What a POM must still fix: one line per io.kubernetes artifact left below the 1.38 models. */
export function clientProblems(pom: string): string[] {
  const bringsIt = versionlessDependencies(pom).some((d) => d.groupId === 'com.adhar.kit' && BRINGS_THE_CLIENT.has(d.artifactId))
  if (!bringsIt) return []
  const managed = new Map<string, string>()
  for (const dm of pom.matchAll(/<dependencyManagement>([\s\S]*?)<\/dependencyManagement>/g)) {
    for (const m of dm[1].matchAll(/<dependency>([\s\S]*?)<\/dependency>/g)) {
      if (tag(m[1], 'groupId') !== 'io.kubernetes') continue
      const artifactId = tag(m[1], 'artifactId')
      const version = tag(m[1], 'version')
      if (artifactId && version) managed.set(artifactId, version)
    }
  }
  const out: string[] = []
  for (const a of CLIENT_ARTIFACTS) {
    const v = managed.get(a)
    if (!v) out.push(`io.kubernetes:${a} is not managed (spring-cloud-kubernetes resolves 27.x)`)
    else if (!(Number(v.split('.')[0]) >= MIN_MAJOR)) out.push(`io.kubernetes:${a} is ${v}, below ${MIN_MAJOR}.0.0`)
  }
  return out
}

Deno.test('every template that brings the Kubernetes Java client manages it at the 1.38 models', () => {
  const problems: string[] = []
  let checked = 0
  for (const rel of filesUnder(TEMPLATES)) {
    if (!rel.endsWith('/pom.xml') || rel.includes('/target/')) continue
    const pom = read(`${TEMPLATES}/${rel}`)
    const p = clientProblems(pom)
    if (versionlessDependencies(pom).some((d) => BRINGS_THE_CLIENT.has(d.artifactId))) checked++
    for (const x of p) problems.push(`${rel}: ${x}`)
  }
  assertEquals(problems, [])
  // springboot-web-service, -hexagon-service, -batch-service, -batch-partitioned, -temporal-worker
  assertEquals(checked >= 5, true, `expected at least 5 templates on adhar-kit-starter, found ${checked}`)
})

Deno.test('a POM pinning only client-java, or an old version, is reported; one without the kit is not', () => {
  const starter = '<dependencies><dependency><groupId>com.adhar.kit</groupId><artifactId>adhar-kit-starter</artifactId></dependency></dependencies>'
  const dm = (entries: [string, string][]) =>
    '<dependencyManagement><dependencies>' +
    entries.map(([a, v]) => `<dependency><groupId>io.kubernetes</groupId><artifactId>${a}</artifactId><version>${v}</version></dependency>`).join('') +
    '</dependencies></dependencyManagement>'

  assertEquals(clientProblems(starter + dm(CLIENT_ARTIFACTS.map((a) => [a, '28.0.0']))), [])
  assertEquals(clientProblems(starter + dm([['client-java', '28.0.0']])).length, 4)
  assertEquals(clientProblems(starter + dm(CLIENT_ARTIFACTS.map((a) => [a, '27.0.1']))).length, 5)
  assertEquals(clientProblems('<dependencies><dependency><groupId>com.adhar.kit</groupId><artifactId>adhar-kit-core</artifactId></dependency></dependencies>'), [])
})
