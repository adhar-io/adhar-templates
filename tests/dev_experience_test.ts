/**
 * The development console and the API-first contract of the JVM web templates.
 *
 *   Arconia Dev UI         every Spring Boot template that runs a Servlet web server carries
 *                          io.arconia:arconia-dev as a RUNTIME, OPTIONAL dependency: it answers at
 *                          /a/dev under `mvn spring-boot:run`, and the repackaged jar (so the image)
 *                          leaves it out. Versioned on the dependency, not through arconia-bom,
 *                          which re-manages libraries the service ships. The gateway (WebFlux) and
 *                          the batch templates (no web server; the process exits) have none: the
 *                          Dev UI is a Servlet and would never start there.
 *   API first              api/openapi.yaml generates the interfaces the controllers implement
 *                          (openapi-generator, interfaceOnly), one per tag, so every operation
 *                          outside the `actuator` tag has a tag and an implementing class, and a
 *                          controller that drifts from the contract fails `mvn compile`.
 *   Swagger UI             shows the committed file, not one derived from the code: the build
 *                          copies api/openapi.yaml onto the classpath (/openapi.yaml for Spring,
 *                          META-INF/openapi.yaml for Quarkus) and springdoc / SmallRye point at it.
 */
import { assert, assertEquals } from '@std/assert'
import { parse as parseYaml } from '@std/yaml'
import { renderContent, type Values } from './lib/render.ts'
import { filesUnder, read, type Template, templates, valuesFor, type Variant } from './lib/templates.ts'

// deno-lint-ignore no-explicit-any
type Doc = Record<string, any>

const VARIANTS: Variant[] = ['defaults', 'all-on', 'all-off']
const byId = (id: string) => templates().find((t) => t.id === id) as Template

/** Servlet web servers: the Dev UI runs in them. */
const DEV_UI = ['springboot-web-service', 'springboot-hexagon-service', 'springboot-temporal-worker']
/** Spring Boot templates where the Dev UI cannot run (WebFlux, or no web server at all). */
const NO_DEV_UI = ['springboot-gateway-service', 'springboot-batch-service', 'springboot-batch-partitioned']
/** Controllers implement interfaces generated from api/openapi.yaml. */
const SPEC_FIRST_SPRING = ['springboot-web-service', 'springboot-hexagon-service']
/** Swagger UI on the committed contract (springdoc). */
const SWAGGER_SPRING = [...SPEC_FIRST_SPRING, 'springboot-gateway-service']

function render(t: Template, rel: string, values: Values): string {
  return renderContent(read(`${t.skeleton}/${rel}`), values)
}

/** The <dependency> blocks of a rendered POM, by groupId:artifactId. */
function dependencies(pom: string): Map<string, string> {
  const out = new Map<string, string>()
  for (const m of pom.matchAll(/<dependency>([\s\S]*?)<\/dependency>/g)) {
    const g = m[1].match(/<groupId>([^<]+)<\/groupId>/)?.[1]
    const a = m[1].match(/<artifactId>([^<]+)<\/artifactId>/)?.[1]
    if (g && a) out.set(`${g}:${a}`, m[1])
  }
  return out
}

/** application.properties as a map; a later line wins, as in Spring. */
function properties(text: string): Record<string, string> {
  const out: Record<string, string> = {}
  for (const line of text.split('\n')) {
    const m = line.match(/^\s*([^#!\s][^=]*?)\s*=\s*(.*)$/)
    if (m) out[m[1]] = m[2].trim()
  }
  return out
}

const pascal = (tag: string) => tag.replace(/(^|[-_ ])(\w)/g, (_, __, c: string) => c.toUpperCase())

for (const id of DEV_UI) {
  Deno.test(`${id}: the Arconia Dev UI is a runtime, optional dependency`, () => {
    const t = byId(id)
    for (const v of VARIANTS) {
      const pom = render(t, 'pom.xml', valuesFor(t, v))
      const dep = dependencies(pom).get('io.arconia:arconia-dev')
      assert(dep, `${id} (${v}): no io.arconia:arconia-dev`)
      assert(/<scope>runtime<\/scope>/.test(dep), `${id} (${v}): arconia-dev is not runtime-scoped`)
      assert(/<optional>true<\/optional>/.test(dep), `${id} (${v}): arconia-dev is not optional, so the image would carry it`)
      assert(/<version>\d+\.\d+\.\d+<\/version>/.test(dep), `${id} (${v}): arconia-dev has no version of its own`)
      assert(!pom.includes('<artifactId>arconia-bom</artifactId>'), `${id} (${v}): arconia-bom re-manages shipped libraries`)
    }
  })
}

for (const id of NO_DEV_UI) {
  Deno.test(`${id}: no Arconia Dev UI where it cannot run`, () => {
    const t = byId(id)
    assert(!read(`${t.skeleton}/pom.xml`).includes('io.arconia'), `${id}: arconia on the classpath of a non-Servlet application`)
  })
}

for (const id of SPEC_FIRST_SPRING) {
  Deno.test(`${id}: controllers implement the interfaces generated from api/openapi.yaml`, () => {
    const t = byId(id)
    const sources = filesUnder(t.skeleton).filter((f) => f.startsWith('src/main/java/') && f.endsWith('.java'))
    for (const v of VARIANTS) {
      const values = valuesFor(t, v)
      const pom = render(t, 'pom.xml', values)
      assert(pom.includes('<artifactId>openapi-generator-maven-plugin</artifactId>'), `${id} (${v}): no openapi-generator`)
      assert(pom.includes('<inputSpec>${project.basedir}/api/openapi.yaml</inputSpec>'), `${id} (${v}): generator does not read api/openapi.yaml`)
      assert(pom.includes('<interfaceOnly>true</interfaceOnly>'), `${id} (${v}): generator writes more than interfaces`)
      const spec = parseYaml(render(t, 'api/openapi.yaml', values)) as Doc
      const tags = new Set<string>()
      for (const [path, item] of Object.entries<Doc>(spec.paths ?? {})) {
        for (const [method, op] of Object.entries<Doc>(item)) {
          if (!op || typeof op !== 'object' || !op.operationId) continue
          assert(Array.isArray(op.tags) && op.tags.length > 0, `${id} (${v}): ${method.toUpperCase()} ${path} has no tag, so no interface`)
          if (!op.tags.includes('actuator')) tags.add(op.tags[0])
        }
      }
      const code = sources.map((f) => render(t, f, values)).join('\n')
      for (const tag of tags) {
        assert(new RegExp(`implements[^{]*\\b${pascal(tag)}Api\\b`).test(code), `${id} (${v}): nothing implements ${pascal(tag)}Api (tag ${tag})`)
      }
    }
  })
}

for (const id of SWAGGER_SPRING) {
  Deno.test(`${id}: Swagger UI shows the committed contract`, () => {
    const t = byId(id)
    for (const v of VARIANTS) {
      const values = valuesFor(t, v)
      const pom = render(t, 'pom.xml', values)
      assert(/<id>serve-api-contract<\/id>[\s\S]*?\/static<\/outputDirectory>[\s\S]*?<include>openapi.yaml<\/include>/.test(pom),
        `${id} (${v}): api/openapi.yaml is not copied to the classpath's static/`)
      const url = filesUnder(t.skeleton).includes('src/main/resources/application.yaml')
        ? (parseYaml(render(t, 'src/main/resources/application.yaml', values)) as Doc)?.springdoc?.['swagger-ui']?.url
        : properties(render(t, 'src/main/resources/application.properties', values))['springdoc.swagger-ui.url']
      assertEquals(url, '/openapi.yaml', `${id} (${v}): springdoc.swagger-ui.url`)
      const spec = parseYaml(render(t, 'api/openapi.yaml', values)) as Doc
      assert((spec.servers ?? []).some((s: Doc) => s.url === '/'), `${id} (${v}): no relative server, so "Try it out" calls the dev host`)
    }
  })
}

Deno.test('quarkus-web-service: generated JAX-RS interfaces and the committed contract at /q/openapi', () => {
  const t = byId('quarkus-web-service')
  for (const v of VARIANTS) {
    const values = valuesFor(t, v)
    const pom = render(t, 'pom.xml', values)
    assert(pom.includes('<artifactId>openapi-generator-maven-plugin</artifactId>'), `quarkus (${v}): no openapi-generator`)
    assert(pom.includes('<inputSpec>${project.basedir}/api/openapi.yaml</inputSpec>'), `quarkus (${v}): generator does not read api/openapi.yaml`)
    assert(/META-INF<\/outputDirectory>[\s\S]*?<include>openapi.yaml<\/include>/.test(pom), `quarkus (${v}): api/openapi.yaml is not copied to META-INF`)
    const props = properties(render(t, 'src/main/resources/application.properties', values))
    assertEquals(props['mp.openapi.scan.disable'], 'true', `quarkus (${v}): SmallRye scans the code`)
  }
})
