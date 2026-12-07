package com.embro.engine.dst;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec acceptance test T4: our reader must give exactly the same stitches as pyembroidery.
 * Fixtures are made by tools/gen_fixtures.py.
 */
class DstReaderCrossCheckTest {

    // pyembroidery command codes
    private static final int STITCH = 0;
    private static final int JUMP = 1;
    private static final int END = 4;
    private static final int COLOR_CHANGE = 5;
    private static final int SEQUIN_MODE = 6;
    private static final int SEQUIN_EJECT = 7;

    @ParameterizedTest
    @ValueSource(strings = {"test_faults", "dotart", "snake", "style"})
    void matchesPyembroidery(String name) throws Exception {
        byte[] dst;
        try (InputStream in = getClass().getResourceAsStream("/samples/" + name + ".dst")) {
            dst = in.readAllBytes();
        }
        JsonNode expected;
        try (InputStream in = getClass().getResourceAsStream("/fixtures/" + name + ".json")) {
            expected = new ObjectMapper().readTree(in).get("stitches");
        }

        List<int[]> ours = toAbsolute(DstReader.read(dst));
        assertThat(ours).hasSize(expected.size());
        for (int i = 0; i < ours.size(); i++) {
            JsonNode e = expected.get(i);
            int[] o = ours.get(i);
            int[] want = {e.get(0).asInt(), e.get(1).asInt(), e.get(2).asInt()};
            if (o[0] != want[0] || o[1] != want[1] || o[2] != want[2]) {
                throw new AssertionError(name + " entry " + i + ": ours " + List.of(o[0], o[1], o[2])
                        + ", pyembroidery " + List.of(want[0], want[1], want[2]));
            }
        }
    }

    private static List<int[]> toAbsolute(DstFile file) {
        List<int[]> out = new ArrayList<>();
        int x = 0;
        int y = 0;
        boolean sequinMode = false;
        boolean ended = false;
        for (DstRecord r : file.records()) {
            if (r.type() == RecordType.END) {
                out.add(new int[]{x, y, END});
                ended = true;
                break;
            }
            x += r.dx();
            y += r.dy();
            int cmd = switch (r.type()) {
                case STITCH -> STITCH;
                case JUMP -> sequinMode ? SEQUIN_EJECT : JUMP;
                case COLOR_CHANGE -> COLOR_CHANGE;
                case SEQUIN_MODE -> SEQUIN_MODE;
                case END -> END;
            };
            if (r.type() == RecordType.SEQUIN_MODE) {
                sequinMode = !sequinMode;
            }
            out.add(new int[]{x, y, cmd});
        }
        if (!ended) {
            out.add(new int[]{x, y, END});
        }
        return out;
    }
}
