package com.embro.engine.dst;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DstCodecTest {

    @Test
    void everyStitchAndJumpStepRoundTrips() {
        for (RecordType type : new RecordType[]{RecordType.STITCH, RecordType.JUMP}) {
            for (int dx = -121; dx <= 121; dx++) {
                for (int dy = -121; dy <= 121; dy++) {
                    DstRecord in = new DstRecord(dx, dy, type);
                    DstRecord out = DstCodec.decode(DstCodec.encode(in), 0);
                    if (!in.equals(out)) {
                        throw new AssertionError(in + " came back as " + out);
                    }
                }
            }
        }
    }

    @Test
    void controlRecordsUseTheStandardBytes() {
        assertThat(DstCodec.encode(DstRecord.end())).containsExactly(0x00, 0x00, (byte) 0xF3);
        assertThat(DstCodec.encode(DstRecord.colorChange())).containsExactly(0x00, 0x00, (byte) 0xC3);
        assertThat(DstCodec.encode(new DstRecord(0, 0, RecordType.SEQUIN_MODE)))
                .containsExactly(0x00, 0x00, (byte) 0x43);
    }

    @Test
    void controlRecordsDecodeToTheirTypes() {
        assertThat(DstCodec.decode(new byte[]{0, 0, (byte) 0xF3}, 0).type()).isEqualTo(RecordType.END);
        assertThat(DstCodec.decode(new byte[]{0, 0, (byte) 0xC3}, 0).type()).isEqualTo(RecordType.COLOR_CHANGE);
        assertThat(DstCodec.decode(new byte[]{0, 0, (byte) 0x43}, 0).type()).isEqualTo(RecordType.SEQUIN_MODE);
        assertThat(DstCodec.decode(new byte[]{0, 0, (byte) 0x83}, 0).type()).isEqualTo(RecordType.JUMP);
        assertThat(DstCodec.decode(new byte[]{0, 0, (byte) 0x03}, 0).type()).isEqualTo(RecordType.STITCH);
    }

    @Test
    void knownBytesDecodeToKnownMoves() {
        // +1 in x is bit 0 of byte 0; +1 in file y is bit 7 of byte 0, which is -1 on screen.
        assertThat(DstCodec.decode(new byte[]{0x01, 0, 0x03}, 0)).isEqualTo(DstRecord.stitch(1, 0));
        assertThat(DstCodec.decode(new byte[]{(byte) 0x80, 0, 0x03}, 0)).isEqualTo(DstRecord.stitch(0, -1));
        // +81 in x is bit 2 of byte 2.
        assertThat(DstCodec.decode(new byte[]{0, 0, 0x07}, 0)).isEqualTo(DstRecord.stitch(81, 0));
    }

    @Test
    void recordsLargerThan121AreRefused() {
        assertThatThrownBy(() -> DstRecord.stitch(122, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DstRecord.jump(0, -122)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DstRecord(0, 0, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
