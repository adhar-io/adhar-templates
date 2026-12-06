package io.adhar.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.temporal.spring.boot.WorkflowImpl;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.yaml.snakeyaml.Yaml;

/**
 * The contract between this code and {@code deploy/base/durableworker.yaml}
 * (design 0029 §6.5, D-32). Temporal has no API that lists a worker's workflow
 * types, so the platform learns them from the DurableWorker: the Console's
 * catalogue and the canvas offer only declared types, the platform starts only
 * declared types, and it delivers signals and approval Updates by the declared
 * names. A type, signal or Update renamed in code but not in the manifest
 * fails here - not as a run the platform refuses in production.
 */
class DurableWorkerContractTest {

    private static final Path DURABLE_WORKER = Path.of("deploy/base/durableworker.yaml");
    private static final Path WORKFLOWS = Path.of("deploy/base/workflows");

    @Test
    void theManifestDeclaresExactlyTheWorkflowsThisWorkerRuns() throws Exception {
        Map<String, Object> params = parameters();
        Map<String, Map<String, Object>> declared = new LinkedHashMap<>();
        for (Map<String, Object> t : list(params.get("workflowTypes"))) {
            declared.put((String) t.get("name"), t);
        }
        Map<String, Class<?>> implemented = workflowInterfaces();

        assertThat(declared.keySet()).as("workflowTypes in " + DURABLE_WORKER).containsExactlyInAnyOrderElementsOf(implemented.keySet());
        for (var e : implemented.entrySet()) {
            Map<String, Object> type = declared.get(e.getKey());
            assertThat(names(type.get("signals"))).as(e.getKey() + " signals").isEqualTo(annotated(e.getValue(), SignalMethod.class));
            assertThat(names(type.get("updates"))).as(e.getKey() + " updates").isEqualTo(annotated(e.getValue(), UpdateMethod.class));
        }
    }

    @Test
    void theDeclaredSchemasDescribeTheArgumentsTheCodeTakes() throws Exception {
        Map<String, Object> params = parameters();
        Map<String, Object> schemas = map(params.get("schemas"));
        for (Map<String, Object> type : list(params.get("workflowTypes"))) {
            Class<?> iface = workflowInterfaces().get((String) type.get("name"));
            Method run = Arrays.stream(iface.getMethods()).filter(m -> m.isAnnotationPresent(WorkflowMethod.class)).findFirst().orElseThrow();
            assertProperties(resolve(map(type.get("input")), schemas), run.getParameterTypes()[0], type.get("name") + " input");
            for (Map<String, Object> s : list(type.get("signals"))) {
                assertProperties(map(s.get("schema")), argument(iface, SignalMethod.class, (String) s.get("name")), "signal " + s.get("name"));
            }
            for (Map<String, Object> u : list(type.get("updates"))) {
                assertProperties(map(u.get("schema")), argument(iface, UpdateMethod.class, (String) u.get("name")), "update " + u.get("name"));
            }
        }
    }

    @Test
    void theWorkerPollsTheQueueItDeclares() throws Exception {
        Map<String, Object> params = parameters();
        Properties app = new Properties();
        try (var in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            app.load(in);
        }
        Matcher fallback = Pattern.compile("\\$\\{ADHAR_TEMPORAL_TASK_QUEUE:(.+)}").matcher(app.getProperty("adhar.temporal.task-queue"));
        assertThat(fallback.matches()).isTrue();
        String declaredQueue = (String) params.getOrDefault("taskQueue", params.get("application"));
        assertThat(fallback.group(1)).as("the task queue a laptop run polls").isEqualTo(declaredQueue);
        assertThat(params.get("application")).isEqualTo(app.getProperty("spring.application.name"));
        assertThat(params.get("mode")).isEqualTo("worker");
    }

    @Test
    void everyCanvasWorkflowCallsADeclaredTypeOnThisWorkersQueue() throws Exception {
        if (!Files.isDirectory(WORKFLOWS)) {
            return; // created without the no-code workflow
        }
        Map<String, Object> params = parameters();
        String queue = (String) params.getOrDefault("taskQueue", params.get("application"));
        Set<String> types = workflowInterfaces().keySet();
        List<Path> files;
        try (Stream<Path> s = Files.list(WORKFLOWS)) {
            files = s.filter(p -> p.toString().endsWith(".yaml")).toList();
        }
        for (Path f : files) {
            Map<String, Object> doc = map(new Yaml().load(Files.readString(f)));
            if (doc.isEmpty()) {
                continue; // rendered empty: created without the no-code workflow
            }
            assertThat(doc.get("kind")).isEqualTo("DurableWorkflow");
            int calls = 0;
            for (Map<String, Object> template : list(map(doc.get("spec")).get("templates"))) {
                for (Map<String, Object> task : list(map(template.get("dag")).get("tasks"))) {
                    Map<String, Object> wf = map(task.get("workflow"));
                    if (wf.isEmpty()) {
                        continue;
                    }
                    calls++;
                    assertThat(types).as(f + " task " + task.get("name")).contains((String) wf.get("type"));
                    assertThat(wf.get("taskQueue")).as(f + " task " + task.get("name")).isEqualTo(queue);
                    Class<?> input = Arrays.stream(workflowInterfaces().get((String) wf.get("type")).getMethods())
                            .filter(m -> m.isAnnotationPresent(WorkflowMethod.class)).findFirst().orElseThrow().getParameterTypes()[0];
                    assertThat(components(input)).as(f + " input").containsAll(map(wf.get("input")).keySet());
                }
            }
            assertThat(calls).as(f + " calls this worker").isPositive();
        }
    }

    // ── reading the code ────────────────────────────────────────────────────

    /** Workflow type name → its @WorkflowInterface, for every @WorkflowImpl in this application. */
    private static Map<String, Class<?>> workflowInterfaces() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(WorkflowImpl.class));
        Map<String, Class<?>> out = new LinkedHashMap<>();
        for (BeanDefinition bd : scanner.findCandidateComponents("io.adhar.service")) {
            for (Class<?> i : Class.forName(bd.getBeanClassName()).getInterfaces()) {
                if (i.isAnnotationPresent(WorkflowInterface.class)) {
                    for (Method m : i.getMethods()) {
                        WorkflowMethod wm = m.getAnnotation(WorkflowMethod.class);
                        if (wm != null) {
                            out.put(wm.name().isEmpty() ? i.getSimpleName() : wm.name(), i);
                        }
                    }
                }
            }
        }
        return out;
    }

    private static Set<String> annotated(Class<?> iface, Class<? extends java.lang.annotation.Annotation> kind) {
        Set<String> out = new TreeSet<>();
        for (Method m : iface.getMethods()) {
            var a = m.getAnnotation(kind);
            if (a != null) {
                String name = a instanceof SignalMethod s ? s.name() : ((UpdateMethod) a).name();
                out.add(name.isEmpty() ? m.getName() : name);
            }
        }
        return out;
    }

    private static Class<?> argument(Class<?> iface, Class<? extends java.lang.annotation.Annotation> kind, String name) {
        for (Method m : iface.getMethods()) {
            var a = m.getAnnotation(kind);
            if (a != null && name.equals(a instanceof SignalMethod s ? s.name() : ((UpdateMethod) a).name())) {
                return m.getParameterTypes()[0];
            }
        }
        throw new AssertionError("no " + kind.getSimpleName() + " named " + name);
    }

    private static Set<String> components(Class<?> record) {
        return Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).collect(Collectors.toCollection(TreeSet::new));
    }

    /** A declared object schema names only fields the argument has, and requires only fields it has. */
    private static void assertProperties(Map<String, Object> schema, Class<?> argument, String what) {
        assertThat(schema).as(what + " schema").isNotEmpty();
        Set<String> fields = components(argument);
        assertThat(fields).as(what + " properties").containsAll(map(schema.get("properties")).keySet());
        List<Object> required = schema.get("required") instanceof List<?> l ? new ArrayList<>(l) : List.of();
        assertThat(fields).as(what + " required").containsAll(required.stream().map(String::valueOf).toList());
    }

    // ── reading the manifest ────────────────────────────────────────────────

    private static Map<String, Object> parameters() throws IOException {
        Map<String, Object> doc = map(new Yaml().load(Files.readString(DURABLE_WORKER)));
        assertThat(doc.get("apiVersion")).isEqualTo("platform.adhar.io/v1alpha1");
        assertThat(doc.get("kind")).isEqualTo("DurableWorker");
        return map(map(doc.get("spec")).get("parameters"));
    }

    private static Map<String, Object> resolve(Map<String, Object> schema, Map<String, Object> schemas) {
        Object ref = schema.get("$ref");
        if (ref instanceof String r && r.startsWith("#/schemas/")) {
            return map(schemas.get(r.substring("#/schemas/".length())));
        }
        return schema;
    }

    private static Set<String> names(Object list) {
        return list(list).stream().map(m -> (String) m.get("name")).collect(Collectors.toCollection(TreeSet::new));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Object o) {
        return o instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
    }
}
