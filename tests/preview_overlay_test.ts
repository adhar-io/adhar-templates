/**
 * Pull-request previews (the platform's ADR-0017): a repository opts in by having
 * preview/kustomization.yaml, so every template that answers at a URL of its own
 * ships one. The platform sets the namespace, the image tag and the hostname; these
 * tests hold the rest — what a preview must not carry, and that it renders for every
 * answer to the form.
 */
import { assert, assertEquals } from '@std/assert'
import { parse as parseYaml, parseAll } from '@std/yaml'
import { renderContent } from './lib/render.ts'
import { exists, filesUnder, read, type Template, templates, valuesFor, type Variant } from './lib/templates.ts'

// deno-lint-ignore no-explicit-any
type Doc = Record<string, any>

const VARIANTS: Variant[] = ['defaults', 'all-on', 'all-off']

/**
 * Served over HTTP, but not previewable. agent-service: its AgentWorkload declares
 * the agent's identity, models and budget to the AI gateway under the application's
 * name, which the dev environment already holds.
 */
const NOT_PREVIEWED = ['agent-service']

const web = templates().filter((t) => exists(`${t.skeleton}/deploy/base/httproute.yaml`))
const previewed = web.filter((t) => !NOT_PREVIEWED.includes(t.id))

function base(t: Template, v: Variant): Doc[] {
  const dir = `${t.skeleton}/deploy/base`
  return filesUnder(dir).filter((f) => f.endsWith('.yaml') && !f.endsWith('kustomization.yaml'))
    .flatMap((f) => parseAll(renderContent(read(`${dir}/${f}`), valuesFor(t, v))) as Doc[])
    .filter((d) => d && d.kind)
}

Deno.test('every template with a route ships a preview overlay, the named exceptions do not', () => {
  assert(previewed.length >= 10, `only ${previewed.length} web templates found`)
  for (const t of web) {
    assertEquals(exists(`${t.skeleton}/preview/kustomization.yaml`), previewed.includes(t), `${t.id}: preview/kustomization.yaml`)
  }
})

for (const t of previewed) {
  Deno.test(`${t.id}: the preview is the base, without what only a lasting environment has`, () => {
    for (const v of VARIANTS) {
      const at = `${t.id} (${v})`
      const k = parseYaml(renderContent(read(`${t.skeleton}/preview/kustomization.yaml`), valuesFor(t, v))) as Doc
      assertEquals(k.resources, ['../deploy/base'], at)
      // The platform's to set; a second writer here would win or clash.
      for (const key of ['namespace', 'images']) assert(!(key in k), `${at}: sets ${key}, which the platform does`)

      const ops: Doc[] = []
      const deleted: Doc[] = []
      for (const p of k.patches as Doc[]) {
        const body = parseYaml(p.patch) as Doc
        if (Array.isArray(body)) ops.push(...body.map((o: Doc) => ({ ...o, kind: p.target.kind })))
        else {
          assertEquals([body.$patch, body.kind], ['delete', p.target.kind], `${at}: a patch that deletes something else than it selects`)
          deleted.push(p.target)
        }
      }
      const env = ops.filter((o) => o.value?.name?.endsWith('_ENVIRONMENT'))
      assertEquals(env.map((o) => o.value.value), ['preview'], `${at}: the environment the pod reports`)

      const gone = (d: Doc) => {
        const target = deleted.find((s) => s.kind === d.kind)
        if (!target) return false
        if (!target.labelSelector) return true
        const [key, value] = target.labelSelector.split('=')
        return d.metadata?.labels?.[key] === value
      }
      for (const d of base(t, v)) {
        const name = `${d.kind}/${d.metadata?.name}`
        const must = ['HorizontalPodAutoscaler', 'PodDisruptionBudget', 'PrometheusRule', 'PodMonitor', 'ServiceMonitor', 'WorkflowTemplate', 'CronWorkflow', 'ScheduledBackup', 'DurableWorker', 'AgentWorkload']
          .includes(d.kind) || d.metadata?.labels?.['adhar.io/resilience-suite'] === 'true'
        assertEquals(gone(d), must, `${at}: ${name} ${must ? 'is deployed with every preview' : 'is missing from the preview'}`)
        if (d.kind === 'Cluster') assert(ops.some((o) => o.kind === 'Cluster' && o.op === 'remove' && o.path === '/spec/backup'), `${at}: ${name} archives to the base's backup location`)
        if (d.kind === 'RoleBinding' && d.subjects?.[0]?.namespace) {
          assertEquals(k.replacements?.[0]?.source, { kind: 'HTTPRoute', fieldPath: 'metadata.namespace' }, `${at}: ${name} names the dev environment's ServiceAccount`)
          assertEquals(k.replacements[0].targets, [{ select: { kind: 'RoleBinding' }, fieldPaths: ['subjects.0.namespace'] }], at)
        }
        // What an optional connection was not provisioned for must not hold the pod.
        if (d.kind === 'Rollout') {
          const spec = d.spec.template.spec
          const refs = [...(spec.containers[0].envFrom ?? []).map((_: Doc, i: number) => `/spec/template/spec/containers/0/envFrom/${i}/configMapRef/optional`),
            ...(spec.volumes ?? []).flatMap((vol: Doc, i: number) => vol.configMap ? [`/spec/template/spec/volumes/${i}/configMap/optional`] : vol.secret ? [`/spec/template/spec/volumes/${i}/secret/optional`] : [])]
            .filter((p) => /emporal/.test(JSON.stringify(p.includes('envFrom') ? spec.containers[0].envFrom : spec.volumes)))
          for (const p of refs) assert(ops.some((o) => o.path === p && o.value === true), `${at}: the pod waits for ever for ${p}`)
        }
      }
    }
  })
}
