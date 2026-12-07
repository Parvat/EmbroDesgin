package com.embro.engine.model;

import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstReader;
import com.embro.engine.dst.DstRecord;
import com.embro.engine.dst.DstWriter;
import com.embro.engine.dst.RecordType;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec: Edge cases, "Trim and sequin codes"; colour stops; empty colour stop. */
class DesignInterpreterTest {

    private static final DstRecord S = DstRecord.stitch(10, 0);
    private static final DstRecord J = DstRecord.jump(50, 0);

    @Test
    void threeJumpsInARowAreOneTrim() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT, S, S, J, J, J, S, S);
        assertThat(types(d)).containsExactly(EventType.STITCH, EventType.STITCH, EventType.TRIM,
                EventType.STITCH, EventType.STITCH, EventType.END);
        StitchEvent trim = d.events().get(2);
        assertThat(trim.fromX()).isEqualTo(20);
        assertThat(trim.x()).isEqualTo(170);
        assertThat(trim.recordCount()).isEqualTo(3);
        assertThat(trim.firstRecord()).isEqualTo(2);
        assertThat(d.trimCount()).isEqualTo(1);
    }

    @Test
    void moreThanThreeJumpsAreStillOneTrim() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT, S, J, J, J, J, J, S);
        assertThat(types(d)).containsExactly(EventType.STITCH, EventType.TRIM, EventType.STITCH, EventType.END);
        assertThat(d.events().get(1).recordCount()).isEqualTo(5);
    }

    @Test
    void oneOrTwoJumpsAreUntrimmedJumps() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT, S, J, S, J, J, S);
        assertThat(types(d)).containsExactly(EventType.STITCH, EventType.JUMP, EventType.STITCH,
                EventType.JUMP, EventType.JUMP, EventType.STITCH, EventType.END);
        assertThat(d.jumpCount()).isEqualTo(3);
        assertThat(d.trimCount()).isZero();
    }

    @Test
    void trimCountFollowsTheMachineProfile() throws Exception {
        InterpretOptions two = new InterpretOptions(2, Set.of());
        Design d = interpret(two, S, J, J, S);
        assertThat(types(d)).containsExactly(EventType.STITCH, EventType.TRIM, EventType.STITCH, EventType.END);
        InterpretOptions four = new InterpretOptions(4, Set.of());
        Design d4 = interpret(four, S, J, J, J, S);
        assertThat(d4.trimCount()).isZero();
        assertThat(d4.jumpCount()).isEqualTo(3);
    }

    @Test
    void onASequinStopOneJumpIsSequinAAndTwoAreSequinB() throws Exception {
        InterpretOptions seq = new InterpretOptions(3, Set.of(1));
        Design d = interpret(seq, S, J, S, DstRecord.colorChange(), S, J, S, J, J, S, J, J, J, S);
        assertThat(types(d)).containsExactly(
                EventType.STITCH, EventType.JUMP, EventType.STITCH, EventType.COLOR_CHANGE,
                EventType.STITCH, EventType.SEQUIN_A, EventType.STITCH, EventType.SEQUIN_B, EventType.STITCH,
                EventType.TRIM, EventType.STITCH, EventType.END);
        assertThat(d.sequinCount()).isEqualTo(2);
        assertThat(d.stops().get(0).sequin()).isFalse();
        assertThat(d.stops().get(1).sequin()).isTrue();
        assertThat(d.stops().get(1).sequinDrops()).isEqualTo(2);
        assertThat(d.stops().get(1).trims()).isEqualTo(1);
    }

    @Test
    void tajimaSequinModeMakesEveryJumpASequinDrop() throws Exception {
        DstRecord mode = new DstRecord(0, 0, RecordType.SEQUIN_MODE);
        Design d = interpret(InterpretOptions.DEFAULT, S, mode, J, J, J, J, mode, J, J, J, S);
        assertThat(types(d)).containsExactly(EventType.STITCH, EventType.SEQUIN_A, EventType.SEQUIN_A,
                EventType.SEQUIN_A, EventType.SEQUIN_A, EventType.TRIM, EventType.STITCH, EventType.END);
        assertThat(d.stops().get(0).sequin()).isTrue();
    }

    @Test
    void colourChangesSplitTheDesignIntoStops() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT, S, S, DstRecord.colorChange(), S, J, J, J, S,
                DstRecord.colorChange(), S);
        assertThat(d.stops()).hasSize(3);
        assertThat(d.stops()).extracting(ColorStop::stitches).containsExactly(2, 2, 1);
        assertThat(d.stops().get(1).trims()).isEqualTo(1);
        assertThat(d.colorChangeCount()).isEqualTo(2);
        assertThat(d.events().get(3).colorStop()).isEqualTo(1);
        // the end event is not part of the last stop's range
        ColorStop last = d.stops().get(2);
        assertThat(d.events().get(last.endEvent()).type()).isEqualTo(EventType.END);
    }

    @Test
    void anEmptyColourStopIsDetected() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT, S, DstRecord.colorChange(), DstRecord.colorChange(), S);
        assertThat(d.stops()).hasSize(3);
        assertThat(d.stops().get(1).isEmpty()).isTrue();
        assertThat(d.stops().get(0).isEmpty()).isFalse();
    }

    @Test
    void eventsAreNumberedFromOneAndPositionsAreAbsolute() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT, DstRecord.stitch(5, 7), DstRecord.stitch(-2, 3));
        assertThat(d.events()).extracting(StitchEvent::number).containsExactly(1, 2, 3);
        StitchEvent second = d.events().get(1);
        assertThat(second.fromX()).isEqualTo(5);
        assertThat(second.fromY()).isEqualTo(7);
        assertThat(second.x()).isEqualTo(3);
        assertThat(second.y()).isEqualTo(10);
        assertThat(second.length()).isEqualTo(Math.hypot(2, 3));
        assertThat(second.lengthMm()).isEqualTo(Math.hypot(2, 3) / 10);
    }

    @Test
    void aCutOffFileStillGivesStopsButNoEndEvent() throws Exception {
        byte[] full = DstWriter.write("cut", List.of(S, S, DstRecord.colorChange(), S));
        DstFile f = DstReader.read(Arrays.copyOf(full, full.length - 3));
        Design d = DesignInterpreter.interpret(f, InterpretOptions.DEFAULT);
        assertThat(types(d)).doesNotContain(EventType.END);
        assertThat(d.stops()).hasSize(2);
        assertThat(d.stops().get(1).endEvent()).isEqualTo(d.events().size());
    }

    @Test
    void anEmptyFileGivesOneEmptyStopAndNoBounds() throws Exception {
        Design d = interpret(InterpretOptions.DEFAULT);
        assertThat(d.stops()).hasSize(1);
        assertThat(d.stitchCount()).isZero();
        assertThat(d.bounds()).containsExactly(0, 0, 0, 0);
    }

    @Test
    void boundsCoverStitchesAndSequinsButNotJumps() throws Exception {
        Design d = interpret(new InterpretOptions(3, Set.of(0)),
                DstRecord.stitch(10, 20), DstRecord.jump(100, 0), DstRecord.jump(100, 0),
                DstRecord.jump(100, 0), DstRecord.stitch(-5, -30), DstRecord.jump(20, 0));
        // trim from x=10 to x=310 is not sewn, but the stitch after it lands at 305
        assertThat(d.bounds()).containsExactly(0, -10, 325, 20);
    }

    @Test
    void optionsRejectAZeroTrimCount() {
        assertThatThrownBy(() -> new InterpretOptions(0, Set.of())).isInstanceOf(IllegalArgumentException.class);
    }

    /** Spec T1 (part): the test-faults file has 4 colour changes and its trims are 3-jump runs. */
    @Test
    void testFaultsFileInterpretsAsExpected() throws Exception {
        byte[] data;
        try (InputStream in = getClass().getResourceAsStream("/samples/test_faults.dst")) {
            data = in.readAllBytes();
        }
        Design d = DesignInterpreter.interpret(DstReader.read(data), InterpretOptions.DEFAULT);
        assertThat(d.colorChangeCount()).isEqualTo(4);
        assertThat(d.stops()).hasSize(5);
        assertThat(d.trimCount()).isEqualTo(11);
        // untrimmed jumps: the move from the start point (record 1), section I (record 438)
        // and section M (records 542 and 543, about 23 mm in two jumps)
        assertThat(d.events().stream().filter(e -> e.type() == EventType.JUMP)
                .map(e -> e.firstRecord() + 1)).containsExactly(1, 438, 542, 543);
        // section L: two colour changes in a row leave an empty stop
        assertThat(d.stops().stream().filter(ColorStop::isEmpty).count()).isEqualTo(1);
    }

    private static Design interpret(InterpretOptions options, DstRecord... records) throws Exception {
        List<DstRecord> list = new ArrayList<>(List.of(records));
        return DesignInterpreter.interpret(DstReader.read(DstWriter.write("t", list)), options);
    }

    private static List<EventType> types(Design d) {
        return d.events().stream().map(StitchEvent::type).toList();
    }
}
