/**
 * Every kit artifact a template depends on WITHOUT a version is one the
 * released adhar-kit actually manages.
 *
 * The skeleton POMs inherit adhar-kit-parent 0.1.0 and leave kit modules (and
 * the SDKs the kit's BOM imports) versionless. The platform builds that parent
 * from adhar-kit's GitHub `main` — the adhar-libraries package force-pushes it
 * into Gitea and the release pipeline publishes it to Nexus — so a template
 * that names a module `main` does not have yet fails EVERY scaffolded build
 * at POM resolution:
 *
 *   'dependencies.dependency.version' for com.adhar.kit:adhar-kit-temporal:jar is missing.
 *
 * That shipped on 2026-12-10: springboot-temporal-worker and springboot-web-service
 * (withTemporal) reached GitHub while adhar-kit-temporal and the temporal-bom
 * import were still uncommitted in the kit, and every Temporal app on a
 * platform failed its first build. Push the kit FIRST, then the template.
 *
 * Needs the network (the BOM on GitHub main):  cd tests && deno task test:net
 * Offline, against a kit checkout that is about to be pushed:
 *   ADHAR_KIT_BOM=../../adhar-kit/adhar-kit-bom/pom.xml deno task test:kit
 */
import { assert } from '@std/assert'
import { filesUnder, read, TEMPLATES } from './lib/templates.ts'

const NET = Deno.env.get('ADHAR_NET_TESTS') === '1'
const LOCAL_BOM = Deno.env.get('ADHAR_KIT_BOM')
const BOM_URL = 'https://raw.githubusercontent.com/adhar-io/adhar-kit/main/adhar-kit-bom/pom.xml'

/** Groups the kit's BOM is the ONLY source of versions for, and how it manages each. */
const KIT_GROUPS: Record<string, 'explicit' | { importedBom: string }> = {
  'com.adhar.kit': 'explicit',
  'io.temporal': { importedBom: 'temporal-bom' },
}

export interface Coordinate {
  groupId: string
  artifactId: string
}

function tag(block: string, name: string): string | undefined {
  return block.match(new RegExp(`<${name}>\\s*([^<]+?)\\s*</${name}>`))?.[1]
}

/** `<dependency>` blocks outside `<dependencyManagement>`, from every template branch. */
export function versionlessDependencies(pom: string): Coordinate[] {
  const body = pom.replace(/<dependencyManagement>[\s\S]*?<\/dependencyManagement>/g, '')
  const out: Coordinate[] = []
  for (const m of body.matchAll(/<dependency>([\s\S]*?)<\/dependency>/g)) {
    const block = m[1]
    const groupId = tag(block, 'groupId')
    const artifactId = tag(block, 'artifactId')
    if (!groupId || !artifactId || tag(block, 'version')) continue
    out.push({ groupId, artifactId })
  }
  return out
}

/** What the BOM's `<dependencyManagement>` names: managed coordinates and imported BOMs. */
export function managedBy(bom: string): { managed: Set<string>; imports: Set<string> } {
  const dm = bom.match(/<dependencyManagement>([\s\S]*?)<\/dependencyManagement>/)?.[1] ?? ''
  const managed = new Set<string>()
  const imports = new Set<string>()
  for (const m of dm.matchAll(/<dependency>([\s\S]*?)<\/dependency>/g)) {
    const groupId = tag(m[1], 'groupId')
    const artifactId = tag(m[1], 'artifactId')
    if (!groupId || !artifactId) continue
    if (tag(m[1], 'scope') === 'import') imports.add(`${groupId}:${artifactId}`)
    else managed.add(`${groupId}:${artifactId}`)
  }
  return { managed, imports }
}

/** Every versionless kit-group dependency of every template the BOM does not manage. */
export function unmanaged(bom: string, poms: Record<string, string>): string[] {
  const { managed, imports } = managedBy(bom)
  const missing: string[] = []
  for (const [path, pom] of Object.entries(poms)) {
    for (const d of versionlessDependencies(pom)) {
      const rule = KIT_GROUPS[d.groupId]
      if (!rule) continue
      const ok = rule === 'explicit'
        ? managed.has(`${d.groupId}:${d.artifactId}`)
        : imports.has(`${d.groupId}:${rule.importedBom}`) || managed.has(`${d.groupId}:${d.artifactId}`)
      if (!ok) missing.push(`${path}: ${d.groupId}:${d.artifactId}`)
    }
  }
  return missing
}

function templatePoms(): Record<string, string> {
  const poms: Record<string, string> = {}
  for (const rel of filesUnder(TEMPLATES)) {
    if (rel.endsWith('/pom.xml') && !rel.includes('/target/')) poms[rel] = read(`${TEMPLATES}/${rel}`)
  }
  return poms
}

Deno.test({
  name: 'every versionless kit dependency in a template is managed by the adhar-kit BOM',
  ignore: !NET && !LOCAL_BOM,
  async fn() {
    const bom = LOCAL_BOM ? Deno.readTextFileSync(LOCAL_BOM) : await (await fetch(BOM_URL)).text()
    assert(bom.includes('<artifactId>adhar-kit-bom</artifactId>'), `not the adhar-kit BOM: ${LOCAL_BOM ?? BOM_URL}`)
    const poms = templatePoms()
    assert(Object.keys(poms).length > 0, 'no template pom.xml found')
    const missing = unmanaged(bom, poms)
    assert(
      missing.length === 0,
      `the kit ${LOCAL_BOM ? `BOM at ${LOCAL_BOM}` : 'on GitHub main'} does not manage what these templates use ` +
        `without a version, so every app scaffolded from them fails its first build. ` +
        `Release the kit first:\n  ${missing.join('\n  ')}`,
    )
  },
})

Deno.test('a kit dependency the BOM does not manage is reported, one the BOM manages is not', () => {
  const bom = `<project><artifactId>adhar-kit-bom</artifactId><dependencyManagement><dependencies>
    <dependency><groupId>com.adhar.kit</groupId><artifactId>adhar-kit-core</artifactId><version>1</version></dependency>
    <dependency><groupId>io.temporal</groupId><artifactId>temporal-bom</artifactId><version>1</version><type>pom</type><scope>import</scope></dependency>
  </dependencies></dependencyManagement></project>`
  const pom = `<project><dependencies>
    <dependency><groupId>com.adhar.kit</groupId><artifactId>adhar-kit-core</artifactId></dependency>
{%- if values.withTemporal %}
    <dependency><groupId>com.adhar.kit</groupId><artifactId>adhar-kit-temporal</artifactId></dependency>
    <dependency><groupId>io.temporal</groupId><artifactId>temporal-testing</artifactId><scope>test</scope></dependency>
{%- endif %}
    <dependency><groupId>com.adhar.kit</groupId><artifactId>adhar-kit-pinned</artifactId><version>2</version></dependency>
    <dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId></dependency>
  </dependencies></project>`
  assert(unmanaged(bom, { 'a/pom.xml': pom }).join() === 'a/pom.xml: com.adhar.kit:adhar-kit-temporal')
  const noTemporalBom = bom.replace(/<dependency><groupId>io.temporal[\s\S]*?<\/dependency>/, '')
  assert(
    unmanaged(noTemporalBom, { 'a/pom.xml': pom }).join() ===
      'a/pom.xml: com.adhar.kit:adhar-kit-temporal,a/pom.xml: io.temporal:temporal-testing',
  )
})
