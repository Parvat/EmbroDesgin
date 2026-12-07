package com.embro.engine.dst;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Spec, "How the code is verified": random designs written and read back must be identical. */
class DstRoundTripProperties {

    @Property(tries = 2000)
    void writeThenReadGivesTheSameRecords(@ForAll("designs") List<DstRecord> records) throws Exception {
        DstFile f = DstReader.read(DstWriter.write("rt", records));
        List<DstRecord> expected = new ArrayList<>(records);
        expected.add(DstRecord.end());
        assertThat(f.records()).isEqualTo(expected);
        assertThat(f.issues()).isEmpty();
    }

    @Property(tries = 500)
    void headerCountsAreTrue(@ForAll("designs") List<DstRecord> records) throws Exception {
        DstHeader h = DstReader.read(DstWriter.write("rt", records)).header();
        assertThat(h.stitchCount()).isEqualTo(records.size() + 1);
        assertThat(h.colorCount()).isEqualTo((int) records.stream()
                .filter(r -> r.type() == RecordType.COLOR_CHANGE).count());
    }

    @Property(tries = 500)
    void writingAnEndRecordDoesNotAddASecondOne(@ForAll("designs") List<DstRecord> records) throws Exception {
        List<DstRecord> withEnd = new ArrayList<>(records);
        withEnd.add(DstRecord.end());
        DstFile f = DstReader.read(DstWriter.write("rt", withEnd));
        assertThat(f.records()).isEqualTo(withEnd);
    }

    @Property(tries = 1000)
    void readerNeverCrashesOnDamagedFiles(@ForAll("designs") List<DstRecord> records,
                                          @ForAll long seed) {
        byte[] data = DstWriter.write("dmg", records);
        Random rnd = new Random(seed);
        int flips = 1 + rnd.nextInt(20);
        for (int i = 0; i < flips; i++) {
            int pos = DstHeader.SIZE + rnd.nextInt(Math.max(1, data.length - DstHeader.SIZE));
            if (pos < data.length) {
                data[pos] = (byte) rnd.nextInt(256);
            }
        }
        int cut = rnd.nextInt(data.length + 1);
        byte[] damaged = java.util.Arrays.copyOf(data, Math.max(cut, 3));
        damaged[0] = 'L';
        damaged[1] = 'A';
        damaged[2] = ':';
        try {
            DstReader.read(damaged);
        } catch (DstFormatException expected) {
            // refusing is fine; crashing is not
        }
    }

    @Provide
    Arbitrary<List<DstRecord>> designs() {
        Arbitrary<Integer> step = Arbitraries.integers().between(-121, 121);
        Arbitrary<DstRecord> move = Combinators.combine(step, step,
                Arbitraries.of(RecordType.STITCH, RecordType.STITCH, RecordType.STITCH, RecordType.JUMP))
                .as(DstRecord::new);
        Arbitrary<DstRecord> control = Arbitraries.of(DstRecord.colorChange(),
                new DstRecord(0, 0, RecordType.SEQUIN_MODE));
        Arbitrary<DstRecord> any = Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(30, move), net.jqwik.api.Tuple.of(1, control));
        return any.list().ofMaxSize(400);
    }
}
