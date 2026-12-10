/**
 * A Spring Boot 4 skeleton that ships `micrometer-registry-otlp` must also ship
 * `spring-boot-opentelemetry`. Boot 4's OtlpMetricsExportAutoConfiguration is
 * conditional on OpenTelemetryProperties, a class in that module; without it the
 * registry sits on the classpath unwired, Spring falls back to an in-memory
 * SimpleMeterRegistry, and nothing an app measures ever leaves its pod. A batch
 * run's metrics died with the pod and the platform's run alerts never saw them
 * (EKS, 2026-12-10). Quarkus wires the registry itself and is exempt.
 */
import { assert } from '@std/assert'
import { filesUnder, read, templates } from './lib/templates.ts'

function dependsOn(pom: string, artifactId: string): boolean {
  const noComments = pom.replace(/<!--[\s\S]*?-->/g, '')
  return new RegExp(`<artifactId>\\s*${artifactId}\\s*</artifactId>`).test(noComments)
}

Deno.test('every Spring skeleton exporting OTLP metrics carries the module that wires the exporter', () => {
  let checked = 0
  for (const t of templates()) {
    for (const f of filesUnder(t.skeleton).filter((f) => f === 'pom.xml' || f.endsWith('/pom.xml'))) {
      const pom = read(`${t.skeleton}/${f}`)
      if (!dependsOn(pom, 'micrometer-registry-otlp') || /io\.quarkus/.test(pom)) continue
      checked++
      assert(
        dependsOn(pom, 'spring-boot-opentelemetry'),
        `${t.id}/${f}: micrometer-registry-otlp without spring-boot-opentelemetry — Boot 4 never wires the OTLP registry and metrics stay in the pod`,
      )
    }
  }
  assert(checked >= 2, `expected at least the two batch skeletons to export OTLP metrics, found ${checked}`)
})
