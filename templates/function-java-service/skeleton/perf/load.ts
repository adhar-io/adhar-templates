// Smoke load test for the function ${{ values.name }}, wired into the
// Performance Center.
//
// The Performance Center reads this file and perf/test.json straight from this
// repository as the test ${{ values.name }}-load. Its target is
// app.kubernetes.io/name=${{ values.name }} — the label the platform's Function
// API puts on every pod of the function — so every run's gate verdict counts
// towards this function's production-readiness scorecard (perf_center_gate)
// and the run report charts the function's own pods.
//
// A function scales to zero when idle. Its first request waits for a pod to
// start (seconds, not milliseconds), so `setup()` wakes it with one request
// before the measured load begins: the thresholds judge the function serving,
// not one cold start. If cold start is what you want to measure, write a
// second test (perf/cold/) that sleeps past the scale-to-zero window between
// requests.
//
// TypeScript, run by k6 as it is: k6 strips the types itself (k6 v1.0 and
// later; the platform runs grafana/k6:1.3.0), so there is no build step.
// `k6 inspect perf/load.ts` checks that k6 loads it; editors take the types
// from @types/k6.
import http from 'k6/http'
import { check, sleep } from 'k6'
import type { Options } from 'k6/options'

const BASE: string = __ENV.BASE_URL || 'http://${{ values.name }}.test.svc.cluster.local'
const PATH: string = __ENV.TARGET_PATH || '/healthz'

export const options: Options = {
  stages: [
    { duration: '30s', target: 10 },
    { duration: '1m', target: 10 },
    { duration: '15s', target: 0 },
  ],
  // The wake-up request is tagged `warmup` and judged by nothing: only the
  // `target` requests count towards the thresholds.
  thresholds: {
    'http_req_duration{name:target}': ['p(95)<${{ values.latencyTargetMs or '500' }}'],
    'http_req_failed{name:target}': ['rate<0.01'],
    checks: ['rate>0.99'],
  },
}

export function setup(): void {
  // Up to two minutes for the first pod; a function that does not wake is a
  // finding, and the measured requests will say so.
  http.get(BASE + PATH, { tags: { name: 'warmup' }, timeout: '120s' })
}

export default function (): void {
  const res = http.get(BASE + PATH, { tags: { name: 'target' } })
  check(res, { 'status is 2xx': (r) => r.status >= 200 && r.status < 300 })
  sleep(0.5)
}
