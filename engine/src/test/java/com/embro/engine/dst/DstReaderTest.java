package com.embro.engine.dst;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** Spec: Edge cases (bad or odd files) and acceptance test T6. */
class DstReaderTest {

    private static final List<DstRecord> SIMPLE = List.of(
            DstRecord.jump(10, 10), DstRecord.stitch(20, 0), DstRecord.stitch(0, 20),
            DstRecord.colorChange(), DstRecord.stitch(-20, 0), DstRecord.end());

    @Test
    void readsAWellFormedFile() throws Exception {
        DstFile f = DstReader.read(DstWriter.write("ok", SIMPLE));
        assertThat(f.records()).isEqualTo(SIMPLE);
        assertThat(f.issues()).isEmpty();
        assertThat(f.hasEnd()).isTrue();
        assertThat(f.header().label()).isEqualTo("ok");
    }

    @Test
    void refusesNull() {
        assertReason(null, DstFormatException.Reason.EMPTY);
    }

    @Test
    void refusesEmptyFile() {
        DstFormatException e = assertReason(new byte[0], DstFormatException.Reason.EMPTY);
        assertThat(e.getMessage()).contains("empty");
    }

    @Test
    void refusesRandomBytes() {
        byte[] junk = new byte[4096];
        new Random(42).nextBytes(junk);
        junk[0] = 'X';
        assertReason(junk, DstFormatException.Reason.NO_DST_HEADER);
    }

    @Test
    void refusesARenamedPesFile() {
        byte[] pes = Arrays.copyOf("#PES0001".getBytes(StandardCharsets.ISO_8859_1), 2000);
        DstFormatException e = assertReason(pes, DstFormatException.Reason.NO_DST_HEADER);
        assertThat(e.getMessage()).contains("PES");
    }

    @Test
    void namesPecAndEmbFilesToo() {
        byte[] pec = Arrays.copyOf("#PEC0001".getBytes(StandardCharsets.ISO_8859_1), 2000);
        assertThat(assertReason(pec, DstFormatException.Reason.NO_DST_HEADER).getMessage()).contains("PEC");
        byte[] emb = new byte[2000];
        emb[0] = (byte) 0xD0;
        emb[1] = (byte) 0xCF;
        assertThat(assertReason(emb, DstFormatException.Reason.NO_DST_HEADER).getMessage()).contains("EMB");
    }

    @Test
    void refusesAFileShorterThanTheHeader() {
        byte[] tiny = "LA:abc\r".getBytes(StandardCharsets.ISO_8859_1);
        assertReason(tiny, DstFormatException.Reason.TOO_SHORT);
    }

    @Test
    void refusesFilesOverTheStitchLimit() {
        int records = DstReader.MAX_RECORDS + 5;
        byte[] big = new byte[DstHeader.SIZE + records * 3];
        System.arraycopy(DstHeader.build("big", 0, 0, 0, 0, 0, 0, 0, 0), 0, big, 0, DstHeader.SIZE);
        DstFormatException e = assertReason(big, DstFormatException.Reason.TOO_LARGE);
        assertThat(e.getMessage()).contains("1,000,000");
    }

    @Test
    void opensACutOffFileAndSaysSo() throws Exception {
        byte[] full = DstWriter.write("cut", SIMPLE);
        byte[] cut = Arrays.copyOf(full, full.length - 3);
        DstFile f = DstReader.read(cut);
        assertThat(f.records()).hasSize(SIMPLE.size() - 1);
        assertThat(f.hasEnd()).isFalse();
        assertThat(f.issues()).extracting(ReadIssue::kind).containsExactly(ReadIssue.Kind.NO_END);
        assertThat(f.issues().get(0).recordIndex()).isEqualTo(SIMPLE.size() - 2);
    }

    @Test
    void reportsStrayBytesAfterACutOff() throws Exception {
        byte[] full = DstWriter.write("cut", SIMPLE);
        byte[] cut = Arrays.copyOf(full, full.length - 1);
        DstFile f = DstReader.read(cut);
        assertThat(f.issues()).extracting(ReadIssue::kind)
                .containsExactly(ReadIssue.Kind.NO_END, ReadIssue.Kind.TRAILING_BYTES);
    }

    @Test
    void ignoresRecordsAfterTheEndAndSaysSo() throws Exception {
        byte[] full = DstWriter.write("x", SIMPLE);
        byte[] extra = Arrays.copyOf(full, full.length + 6);
        System.arraycopy(DstCodec.encode(DstRecord.stitch(5, 5)), 0, extra, full.length, 3);
        System.arraycopy(DstCodec.encode(DstRecord.stitch(5, 5)), 0, extra, full.length + 3, 3);
        DstFile f = DstReader.read(extra);
        assertThat(f.records()).isEqualTo(SIMPLE);
        assertThat(f.issues()).singleElement().satisfies(i -> {
            assertThat(i.kind()).isEqualTo(ReadIssue.Kind.DATA_AFTER_END);
            assertThat(i.message()).startsWith("2 record");
        });
    }

    @Test
    void headerOnlyFileOpensWithNoRecords() throws Exception {
        byte[] onlyHeader = DstHeader.build("empty", 0, 0, 0, 0, 0, 0, 0, 0);
        DstFile f = DstReader.read(onlyHeader);
        assertThat(f.records()).isEmpty();
        assertThat(f.hasEnd()).isFalse();
        assertThat(f.issues()).extracting(ReadIssue::kind).containsExactly(ReadIssue.Kind.NO_END);
    }

    private static DstFormatException assertReason(byte[] data, DstFormatException.Reason reason) {
        DstFormatException e = catchThrowableOfType(DstFormatException.class, () -> DstReader.read(data));
        assertThat(e).as("expected the file to be refused").isNotNull();
        assertThat(e.reason()).isEqualTo(reason);
        assertThat(e.getMessage()).startsWith(reason == DstFormatException.Reason.TOO_LARGE ? "This file" : "This isn't a DST file");
        return e;
    }
}
