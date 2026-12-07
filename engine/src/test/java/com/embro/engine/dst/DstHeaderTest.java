package com.embro.engine.dst;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class DstHeaderTest {

    @Test
    void builtHeaderReadsBack() {
        byte[] bytes = DstHeader.build("Paisley 07", 1234, 5, 300, 20, 40, 10, 7, -3);
        assertThat(bytes).hasSize(DstHeader.SIZE);
        DstHeader h = DstHeader.parse(bytes);
        assertThat(h.label()).isEqualTo("Paisley 07");
        assertThat(h.stitchCount()).isEqualTo(1234);
        assertThat(h.colorCount()).isEqualTo(5);
        assertThat(h.plusX()).isEqualTo(300);
        assertThat(h.minusX()).isEqualTo(20);
        assertThat(h.plusY()).isEqualTo(40);
        assertThat(h.minusY()).isEqualTo(10);
        assertThat(h.fields()).containsEntry("AX", "+    7").containsEntry("AY", "-    3");
    }

    @Test
    void longLabelIsCutTo16Characters() {
        byte[] bytes = DstHeader.build("A very long design name", 1, 0, 0, 0, 0, 0, 0, 0);
        assertThat(DstHeader.parse(bytes).label()).isEqualTo("A very long desi");
    }

    @Test
    void nullLabelBecomesEmpty() {
        assertThat(DstHeader.parse(DstHeader.build(null, 1, 0, 0, 0, 0, 0, 0, 0)).label()).isEmpty();
    }

    @Test
    void missingOrBrokenNumbersBecomeMinusOne() {
        byte[] bytes = header("LA:test\rST:abc\rCO:  2\r");
        DstHeader h = DstHeader.parse(bytes);
        assertThat(h.stitchCount()).isEqualTo(-1);
        assertThat(h.colorCount()).isEqualTo(2);
        assertThat(h.plusX()).isEqualTo(-1);
    }

    @Test
    void unreadableCharactersAreReplaced() {
        byte[] bytes = header("LA:deé\u0001sign\r");
        assertThat(DstHeader.parse(bytes).label()).isEqualTo("de??sign");
    }

    @Test
    void newlineSeparatorsAlsoWork() {
        DstHeader h = DstHeader.parse(header("LA:x\nST:   10\n"));
        assertThat(h.stitchCount()).isEqualTo(10);
    }

    @Test
    void shortInputIsParsedAsFarAsItGoes() {
        DstHeader h = DstHeader.parse("LA:tiny".getBytes(StandardCharsets.ISO_8859_1));
        assertThat(h.label()).isEqualTo("tiny");
    }

    private static byte[] header(String text) {
        byte[] out = new byte[DstHeader.SIZE];
        Arrays.fill(out, (byte) ' ');
        byte[] t = text.getBytes(StandardCharsets.ISO_8859_1);
        System.arraycopy(t, 0, out, 0, t.length);
        out[t.length] = 0x1A;
        return out;
    }
}
