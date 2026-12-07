package com.embro.engine.analysis;

import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstReader;
import com.embro.engine.model.Design;
import com.embro.engine.model.DesignInterpreter;
import com.embro.engine.model.InterpretOptions;
import com.embro.engine.model.StitchEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec acceptance tests T1 (test-faults file), T2 (clean engine samples) and T5 (speed, checks part). */
class AcceptanceTest {

    private static final MachineProfile MACHINE = new MachineProfile("Machine A", 20, 300, 9, 1, 400, 500, 3);

    /** Expected check and severity for each section of the answer key (tools/make_test_faults.py). */
    private static final Map<String, List<String>> EXPECTED = Map.ofEntries(
            Map.entry("B", List.of("C6:ERROR")),
            Map.entry("C", List.of("C6:WARNING")),
            Map.entry("D", List.of("C7:WARNING")),
            Map.entry("E", List.of("C12:WARNING", "C7:WARNING")),
            Map.entry("F", List.of("C8:ERROR")),
            Map.entry("G", List.of("C8:ERROR")),
            Map.entry("H", List.of("C6:ERROR")),
            Map.entry("I", List.of("C9:ERROR")),
            Map.entry("J", List.of("C7:WARNING")),
            Map.entry("K", List.of("C10:WARNING")),
            Map.entry("L", List.of("C11:WARNING")),
            Map.entry("M", List.of("C9:ERROR")));

    @Test
    void t1EveryFaultIsFlaggedAndTheReferenceIsClean() throws Exception {
        DstFile f = DstReader.read(bytes("/samples/test_faults.dst"));
        Design d = DesignInterpreter.interpret(f, InterpretOptions.DEFAULT);
        CheckReport r = Checker.run(new Checker.Input(f, d, MACHINE, null, null));
        Map<String, int[]> sections = sectionEventRanges(d);

        for (Map.Entry<String, List<String>> e : EXPECTED.entrySet()) {
            int[] range = sections.get(e.getKey());
            for (String want : e.getValue()) {
                String[] p = want.split(":");
                boolean found = r.alerts().stream().anyMatch(a -> a.check().name().equals(p[0])
                        && a.severity().name().equals(p[1])
                        && overlaps(a, range));
                assertThat(found).as("section " + e.getKey() + " should raise " + want + "; alerts: " + r.alerts()).isTrue();
            }
        }
        int[] a = sections.get("A");
        assertThat(r.alerts().stream().filter(al -> al.firstNumber() > 0 && overlaps(al, a)).toList())
                .as("reference section A must be clean").isEmpty();
        assertThat(r.alerts().stream().filter(al -> al.check() == CheckId.C2).toList())
                .as("the test file's header is right").isEmpty();
        assertThat(r.result()).isEqualTo(CheckReport.Result.FAIL);
    }

    @Test
    void t2CleanEngineSamplePasses() throws Exception {
        CheckReport r = check("dotart");
        assertThat(r.alerts()).isEmpty();
        assertThat(r.result()).isEqualTo(CheckReport.Result.PASS);
    }

    @Test
    void t2OlderSamplesOnlyHaveTheKnownLongStitchWarnings() throws Exception {
        for (String name : List.of("snake", "style")) {
            CheckReport r = check(name);
            assertThat(r.errorCount()).as(name).isZero();
            assertThat(r.alerts()).as(name).allSatisfy(a -> assertThat(a.check()).isEqualTo(CheckId.C7));
            assertThat(r.result()).isEqualTo(CheckReport.Result.REVIEW);
        }
    }

    @Test
    void t5ChecksOn50000StitchesAreFast() throws Exception {
        DstFile f = DstReader.read(bytes("/samples/dotart.dst"));
        Design d = DesignInterpreter.interpret(f, InterpretOptions.DEFAULT);
        Checker.run(new Checker.Input(f, d, MACHINE, null, null)); // warm up
        long t = System.nanoTime();
        Checker.run(new Checker.Input(f, d, MACHINE, null, null));
        long ms = (System.nanoTime() - t) / 1_000_000;
        assertThat(d.stitchCount()).isGreaterThan(40_000);
        assertThat(ms).as("checks took " + ms + " ms").isLessThan(1000);
    }

    private CheckReport check(String name) throws Exception {
        DstFile f = DstReader.read(bytes("/samples/" + name + ".dst"));
        return Checker.run(new Checker.Input(f, DesignInterpreter.interpret(f, InterpretOptions.DEFAULT), MACHINE, null, null));
    }

    private static boolean overlaps(Alert a, int[] range) {
        return a.firstNumber() <= range[1] && a.lastNumber() >= range[0];
    }

    /** Section record ranges from the answer key, turned into event-number ranges. */
    private Map<String, int[]> sectionEventRanges(Design d) throws Exception {
        JsonNode json = new ObjectMapper().readTree(bytes("/samples/test_faults_sections.json"));
        Map<String, int[]> out = new HashMap<>();
        for (JsonNode s : json.get("sections")) {
            int r1 = s.get(1).asInt() - 1;
            int r2 = s.get(2).asInt() - 1;
            int first = -1;
            int last = -1;
            for (StitchEvent e : d.events()) {
                int lastRecord = e.firstRecord() + e.recordCount() - 1;
                if (first < 0 && lastRecord >= r1) {
                    first = e.number();
                }
                if (e.firstRecord() <= r2) {
                    last = e.number();
                }
            }
            // a trim right before or after a section belongs to it (ties are checked at trims)
            out.put(s.get(0).asText(), new int[]{first - 1, last + 1});
        }
        assertThat(out.keySet()).containsAll(Set.of("A", "B", "M"));
        return out;
    }

    private byte[] bytes(String path) throws Exception {
        try (InputStream in = getClass().getResourceAsStream(path)) {
            return in.readAllBytes();
        }
    }
}
