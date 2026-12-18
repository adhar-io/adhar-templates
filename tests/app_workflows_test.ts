/**
 * App workflows in the web-service templates (design 0026 §5.3, W3-T1).
 *
 * An application keeps its Argo Workflows definitions in `deploy/base/workflows/`, one file each,
 * listed by that directory's kustomization.yaml, which `deploy/base/kustomization.yaml` includes
 * ONCE — so Kargo promotes them with the freight, and the console's workflow designer has a place to
 * publish into (it appends to both lists, apps/console/app/server/workflows/publish.ts).
 *
 * The example, `<name>-db-migration-check`, is opt-in (`withWorkflows`) and renders only with the
 * database: a WorkflowTemplate on a cluster without Argo Workflows' CRD (the local profile) fails the
 * application's whole Argo CD sync. What has to hold when it renders, and why:
 *
 *   the CNPG credential          Secret `<name>-db-app`, key `uri` — the Secret CloudNativePG mints for
 *                                the Cluster database.yaml declares; any other name never exists
 *   no serviceAccountName        the platform's workflowDefaults run pods as `adhar-workflow`; naming a
 *                                reserved account is refused by Kyverno
 *   the parameter by Argo        `{{inputs.parameters.requiredTables}}` must survive the scaffolders
 *                                (they leave a bare `{{…}}` alone) for Argo to substitute
 *   names as psql variables      a table name from a run parameter is never spliced into SQL
 *   the verdict                  a missing table or a failed Flyway migration fails the run
 */
import { assert, assertEquals, assertMatch } from '@std/assert'
import { parse as parseYaml } from '@std/yaml'
import { renderContent, type Values } from './lib/render.ts'
import { exists, read, ROOT, type Template, templates, valueKeys, valuesFor } from './lib/templates.ts'

// deno-lint-ignore no-explicit-any
type Doc = Record<string, any>

const WEB = ['springboot-web-service', 'python-web-service', 'quarkus-web-service'].map((id) => templates().find((t) => t.id === id) as Template)
const DIR = 'deploy/base/workflows'

function render(t: Template, rel: string, v: Values): string {
  return renderContent(read(`${t.skeleton}/${rel}`), v)
}

function on(t: Template, set: Values = { withWorkflows: true, withDatabase: true }): Values {
  return valuesFor(t, 'defaults', 'demo-app', set)
}

function template(t: Template, v: Values = on(t)): Doc {
  return parseYaml(render(t, `${DIR}/db-migration-check.yaml`, v)) as Doc
}

function script(t: Template): string {
  return template(t).spec.templates[0].script.source
}

async function runScript(t: Template, env: Record<string, string>): Promise<{ code: number; out: string }> {
  const stub = read(`${ROOT}/tests/lib/psql-stub.sh`)
  const r = await new Deno.Command('bash', {
    args: ['-c', `${stub}\n${script(t)}`],
    env: { DATABASE_URL: 'postgresql://app@db.invalid/app', REQUIRED_TABLES: '', ...env },
    stdout: 'piped',
    stderr: 'piped',
  }).output()
  const d = new TextDecoder()
  return { code: r.code, out: d.decode(r.stdout) + d.decode(r.stderr) }
}

Deno.test('withWorkflows is a form option the skeleton receives, off by default', () => {
  for (const t of WEB) {
    assert(valueKeys(t).has('withWorkflows'), `${t.id}: fetch:template must pass withWorkflows to the skeleton`)
    assertEquals(valuesFor(t, 'defaults').withWorkflows, false, `${t.id}: off unless asked for`)
  }
})

Deno.test('deploy/base includes the workflows directory exactly once, whatever the options', () => {
  for (const t of WEB) {
    for (const v of [valuesFor(t, 'defaults'), valuesFor(t, 'all-on'), valuesFor(t, 'all-off'), on(t)]) {
      const k = parseYaml(render(t, 'deploy/base/kustomization.yaml', v)) as Doc
      assertEquals(k.resources.filter((r: string) => r === 'workflows').length, 1, `${t.id}: deploy/base/kustomization.yaml lists workflows once`)
      const w = parseYaml(render(t, `${DIR}/kustomization.yaml`, v)) as Doc
      assertEquals(w.kind, 'Kustomization')
      assert(Array.isArray(w.resources), `${t.id}: ${DIR}/kustomization.yaml has a resources list the console can append to`)
      for (const r of w.resources) assert(exists(`${t.skeleton}/${DIR}/${r}`), `${t.id}: ${DIR}/${r} is listed but not in the skeleton`)
    }
  }
})

Deno.test('the example renders only with both withWorkflows and the database', () => {
  for (const t of WEB) {
    for (const set of [{}, { withWorkflows: true, withDatabase: false }, { withWorkflows: false, withDatabase: true }]) {
      const v = on(t, set)
      assertEquals(render(t, `${DIR}/db-migration-check.yaml`, v).trim(), '', `${t.id} ${JSON.stringify(set)}: nothing to deploy`)
      assertEquals((parseYaml(render(t, `${DIR}/kustomization.yaml`, v)) as Doc).resources, [], `${t.id} ${JSON.stringify(set)}`)
    }
    assertEquals((parseYaml(render(t, `${DIR}/kustomization.yaml`, on(t))) as Doc).resources, ['db-migration-check.yaml'], t.id)
  }
  // In-service batch switches the database on (template.yaml's `or`), so it carries the check too.
  const spring = WEB[0]
  assertEquals(template(spring, on(spring, { withWorkflows: true, inServiceBatch: true })).kind, 'WorkflowTemplate')
})

Deno.test('the check reads the credential CloudNativePG mints for the service database', () => {
  for (const t of WEB) {
    const v = on(t)
    const cluster = parseYaml(render(t, 'deploy/base/database.yaml', v).split(/^---$/m)[0]) as Doc
    assertEquals(cluster.kind, 'Cluster')
    const wt = template(t)
    assertEquals(wt.apiVersion, 'argoproj.io/v1alpha1')
    assertEquals(wt.kind, 'WorkflowTemplate')
    assertEquals(wt.metadata.name, 'demo-app-db-migration-check')
    assertEquals(wt.metadata.labels['adhar.io/application'], 'demo-app')
    const env = wt.spec.templates[0].script.env
    const url = env.find((e: Doc) => e.name === 'DATABASE_URL')
    assertEquals(url.valueFrom.secretKeyRef, { name: `${cluster.metadata.name}-app`, key: 'uri' }, `${t.id}: CNPG names its app Secret <cluster>-app`)
  }
})

Deno.test('the check runs as the platform chooses, read-only, pinned and bounded', () => {
  for (const t of WEB) {
    const wt = template(t)
    const text = JSON.stringify(wt)
    assert(!/serviceAccountName/.test(text), `${t.id}: workflowDefaults choose adhar-workflow; naming an account is refused or reserved`)
    assert(wt.spec.activeDeadlineSeconds > 0 && wt.spec.activeDeadlineSeconds <= 3600, `${t.id}: bounded`)
    const s = wt.spec.templates[0].script
    assertMatch(s.image, /^postgres:\d+\.\d+(-alpine)?$/, `${t.id}: a released postgres tag, never latest`)
    assertEquals(s.securityContext.runAsNonRoot, true)
    assertEquals(s.securityContext.allowPrivilegeEscalation, false)
    assertEquals(s.securityContext.capabilities.drop, ['ALL'])
    assert(s.resources?.limits?.memory, `${t.id}: a memory limit`)
    assertEquals(wt.spec.entrypoint, wt.spec.templates[0].name)
  }
})

Deno.test('requiredTables reaches the script through Argo, and names reach SQL only as psql variables', async () => {
  for (const t of WEB) {
    const wt = template(t)
    assertEquals(wt.spec.arguments.parameters.map((p: Doc) => p.name), ['requiredTables'])
    assertEquals(wt.spec.templates[0].inputs.parameters.map((p: Doc) => p.name), ['requiredTables'])
    const env = wt.spec.templates[0].script.env.find((e: Doc) => e.name === 'REQUIRED_TABLES')
    assertEquals(env.value, '{{inputs.parameters.requiredTables}}', `${t.id}: left for Argo to substitute, never by the scaffolder`)
    const src = script(t)
    assert(!src.includes('{{'), `${t.id}: Argo substitutes {{…}} inside a script source too; the parameter travels by env only`)
    for (const body of src.matchAll(/<<'SQL'\n([\s\S]*?)\nSQL\n/g)) {
      assert(!body[1].includes('$'), `${t.id}: SQL heredocs carry no shell expansion: ${body[1]}`)
    }
    assert(!/<<\s*SQL/.test(src), `${t.id}: every SQL heredoc is quoted (<<'SQL'), so the shell expands nothing in it`)
    const syntax = await new Deno.Command('bash', { args: ['-n', '-c', src], stderr: 'piped' }).output()
    assert(syntax.success, `${t.id}: ${new TextDecoder().decode(syntax.stderr)}`)
  }
})

Deno.test('the check passes a healthy database and fails a missing table or a failed migration', async () => {
  for (const t of WEB) {
    let r = await runScript(t, { REQUIRED_TABLES: ' orders , billing.invoices', STUB_TABLES: 'orders,billing.invoices' })
    assertEquals(r.code, 0, `${t.id}: healthy\n${r.out}`)
    assertMatch(r.out, /table billing\.invoices: present/)
    assertMatch(r.out, /migration history: none/)
    assertMatch(r.out, /^OK$/m)

    r = await runScript(t, { REQUIRED_TABLES: 'orders,customers', STUB_TABLES: 'orders' })
    assertEquals(r.code, 1, `${t.id}: a missing table fails the run\n${r.out}`)
    assertMatch(r.out, /table customers: MISSING/)
    assertMatch(r.out, /FAIL: 1 required table\(s\) missing/)

    r = await runScript(t, { STUB_HISTORY: 'flyway_schema_history', STUB_FLYWAY_FAILED: '1' })
    assertEquals(r.code, 1, `${t.id}: a failed Flyway migration fails the run\n${r.out}`)
    assertMatch(r.out, /FAIL: 1 failed Flyway migration/)

    r = await runScript(t, { STUB_HISTORY: 'flyway_schema_history', STUB_FLYWAY_FAILED: '0' })
    assertEquals(r.code, 0, `${t.id}: a clean Flyway history passes\n${r.out}`)
    assertMatch(r.out, /migration history: flyway/)

    r = await runScript(t, { STUB_HISTORY: 'alembic_version' })
    assertEquals(r.code, 0, `${t.id}\n${r.out}`)
    assertMatch(r.out, /migration history: alembic/)

    r = await runScript(t, { STUB_UP: '0' })
    assertEquals(r.code, 1, `${t.id}: an unreachable database fails the run\n${r.out}`)
    assertMatch(r.out, /FAIL: the database refused six connection attempts: psql: error: connection refused/)
  }
})
