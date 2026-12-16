/**
 * Every template whose workload SERVES REQUESTS ships a Performance Center test
 * (`perf/test.json` + `perf/load.ts`), and the test is attributed to the
 * application it measures.
 *
 * The Performance Center lists an application's tests from the `perf/` folder
 * of its repository, and the scorecard counts a run towards an application by
 * the `app=` / `app.kubernetes.io/name=` term of the test's target selector.
 * The five function templates shipped no `perf/` at all, so a function — which
 * serves HTTP like any service — appeared nowhere in the Performance Center
 * and its scorecard never had a load test (deno-func on the Civo cluster,
 * 2026-12-16). A batch job and a Temporal worker serve no requests: they ship
 * no test, and the console lists them as not load-testable.
 */
import { assert, assertEquals } from '@std/assert'
import { parse as parseYaml } from '@std/yaml'
import { renderContent } from './lib/render.ts'
import { exists, read, type Template, templates, valuesFor } from './lib/templates.ts'

/** Workloads that serve no requests, so there is nothing to load-test. */
const NOT_LOAD_TESTABLE = new Set(['batch', 'durable-worker'])

function workload(t: Template): string {
  return read(`${t.dir}/template.yaml`).match(/adhar\.io\/workload:\s*([a-z-]+)/)?.[1] ?? 'service'
}

function render(t: Template, rel: string): string {
  return renderContent(read(`${t.skeleton}/${rel}`), valuesFor(t, 'defaults'))
}

const NAME = 'demo-app'

Deno.test('every template that serves requests ships a Performance Center test', () => {
  const missing: string[] = []
  for (const t of templates()) {
    const w = workload(t)
    const has = exists(`${t.skeleton}/perf/test.json`) && (exists(`${t.skeleton}/perf/load.ts`) || exists(`${t.skeleton}/perf/load.js`))
    if (NOT_LOAD_TESTABLE.has(w)) continue
    if (!has) missing.push(`${t.id} (${w})`)
  }
  assertEquals(missing, [], `no perf/test.json + perf/load.ts in: ${missing.join(', ')}`)
})

Deno.test('each shipped test is attributed to its application through a label its pods carry', () => {
  let checked = 0
  for (const t of templates()) {
    if (!exists(`${t.skeleton}/perf/test.json`)) continue
    const cfg = JSON.parse(render(t, 'perf/test.json'))
    const terms = String(cfg.target?.selector ?? '').split(',').map((x: string) => x.trim().split('='))
    const term = terms.find(([k]: string[]) => k === 'app' || k === 'app.kubernetes.io/name')
    assert(term, `${t.id}: the target selector names no app= / app.kubernetes.io/name= term, so no run counts towards the app`)
    assertEquals(term[1], NAME, `${t.id}: the target selector names ${term[1]}, not the application`)
    assertEquals(cfg.target.namespace, cfg.namespace, `${t.id}: the test runs in ${cfg.namespace} but targets ${cfg.target.namespace}`)
    if (workload(t) === 'function') {
      // The Function composition labels a function's pods with
      // app.kubernetes.io/name and adhar.io/application — never `app` — so an
      // app= selector would chart no pods and match nothing.
      assertEquals(term[0], 'app.kubernetes.io/name', `${t.id}: a function's pods carry app.kubernetes.io/name, not ${term[0]}`)
    } else {
      const base = [...Deno.readDirSync(`${t.skeleton}/deploy/base`)].filter((e) => e.isFile && /\.ya?ml$/.test(e.name))
        .map((e) => render(t, `deploy/base/${e.name}`)).join('\n')
      assert(
        new RegExp(`^\\s*${term[0].replace(/[./]/g, '\\$&')}:\\s*"?${NAME}"?\\s*$`, 'm').test(base),
        `${t.id}: no workload in deploy/base carries the label ${term[0]}: ${NAME} the test targets`,
      )
    }
    checked++
  }
  assert(checked >= 15, `only ${checked} templates' tests were checked`)
})

Deno.test('a function test wakes the function and judges only the measured requests', () => {
  const fns = templates().filter((t) => workload(t) === 'function')
  assertEquals(fns.length, 5, `expected the five function templates, found ${fns.map((t) => t.id).join(', ')}`)
  for (const t of fns) {
    const script = render(t, 'perf/load.ts')
    const cfg = JSON.parse(render(t, 'perf/test.json'))
    assert(/export function setup\(\)[\s\S]*?name: 'warmup'[\s\S]*?timeout: '120s'/.test(script), `${t.id}: setup() no longer wakes the function from zero`)
    for (const m of ['http_req_duration', 'http_req_failed']) {
      assert(script.includes(`'${m}{name:target}'`), `${t.id}: ${m} is judged over the wake-up request too`)
      assert(
        cfg.thresholds.some((x: { metric: string }) => x.metric === `${m}{name:target}`),
        `${t.id}: test.json does not show the ${m}{name:target} threshold the script enforces`,
      )
    }
    // The route the test and the resilience suite hit must be one the
    // function serves.
    const path = cfg.env.TARGET_PATH
    const suite = JSON.parse((parseYaml(render(t, 'deploy/base/resilience.yaml')) as { data: Record<string, string> }).data['suite.json'])
    assertEquals(suite.perf.path, path, `${t.id}: the runner's load test and the Performance Center test hit different routes`)
    assertEquals(suite.probePath, path, `${t.id}: the chaos probe watches a route the test does not`)
    const sources = [...walk(t.skeleton)].filter((f) => /\.(ts|go|java|py)$/.test(f) && !/(^|\/)(test|perf)\//.test(f.slice(t.skeleton.length)))
    assert(sources.some((f) => read(f).includes(path)), `${t.id}: no source file serves ${path}`)
  }
})

Deno.test('every resilience suite a template ships is deployed', () => {
  for (const t of templates()) {
    if (!exists(`${t.skeleton}/deploy/base/resilience.yaml`)) continue
    const k = parseYaml(render(t, 'deploy/base/kustomization.yaml')) as { resources?: string[] }
    assert((k.resources ?? []).includes('resilience.yaml'), `${t.id}: deploy/base/resilience.yaml is not in the kustomization, so the runner never reads it`)
  }
})

function* walk(dir: string): Generator<string> {
  for (const e of Deno.readDirSync(dir)) {
    const p = `${dir}/${e.name}`
    if (e.isDirectory) {
      if (e.name !== 'node_modules') yield* walk(p)
    } else yield p
  }
}
