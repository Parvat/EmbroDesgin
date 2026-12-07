package com.embro.engine.dst;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads DST files.
 * <p>
 * A file that is not a DST at all is refused with {@link DstFormatException}. A DST with
 * problems (cut off, stray bytes) is still opened, and the problems are listed in
 * {@link DstFile#issues()} so the checks can report them.
 */
public final class DstReader {

    /** Most records the app accepts (spec: up to 1,000,000 stitches). */
    public static final int MAX_RECORDS = 1_000_000;

    private DstReader() {
    }

    /** Reads a whole DST file from its bytes. */
    public static DstFile read(byte[] data) throws DstFormatException {
        if (data == null || data.length == 0) {
            throw new DstFormatException(DstFormatException.Reason.EMPTY,
                    "This isn't a DST file: the file is empty.");
        }
        if (!startsWithLabel(data)) {
            throw new DstFormatException(DstFormatException.Reason.NO_DST_HEADER,
                    "This isn't a DST file: it doesn't start with a DST header" + guessFormat(data) + ".");
        }
        if (data.length < DstHeader.SIZE) {
            throw new DstFormatException(DstFormatException.Reason.TOO_SHORT,
                    "This isn't a DST file: it is " + data.length
                            + " bytes, shorter than a DST header (512 bytes).");
        }
        DstHeader header = DstHeader.parse(data);
        int body = data.length - DstHeader.SIZE;
        int whole = body / DstCodec.RECORD_SIZE;
        if (whole > MAX_RECORDS + 1) {
            throw new DstFormatException(DstFormatException.Reason.TOO_LARGE,
                    "This file has " + String.format("%,d", whole)
                            + " records. The app opens files up to 1,000,000 stitches.");
        }

        List<DstRecord> records = new ArrayList<>(whole);
        List<ReadIssue> issues = new ArrayList<>();
        int offset = DstHeader.SIZE;
        boolean ended = false;
        for (int i = 0; i < whole; i++, offset += DstCodec.RECORD_SIZE) {
            DstRecord r = DstCodec.decode(data, offset);
            records.add(r);
            if (r.type() == RecordType.END) {
                ended = true;
                int after = whole - i - 1;
                if (after > 0) {
                    issues.add(new ReadIssue(ReadIssue.Kind.DATA_AFTER_END, i,
                            after + " record(s) after the end mark were ignored."));
                }
                break;
            }
        }
        if (!ended) {
            issues.add(new ReadIssue(ReadIssue.Kind.NO_END, records.size() - 1,
                    "File ends early: there is no end mark, so the file may have been cut off."));
            if (body % DstCodec.RECORD_SIZE != 0) {
                issues.add(new ReadIssue(ReadIssue.Kind.TRAILING_BYTES, -1,
                        (body % DstCodec.RECORD_SIZE) + " stray byte(s) at the end of the file."));
            }
        }
        return new DstFile(header, records, issues);
    }

    private static boolean startsWithLabel(byte[] data) {
        return data.length >= 3 && data[0] == 'L' && data[1] == 'A' && data[2] == ':';
    }

    private static String guessFormat(byte[] data) {
        String start = new String(data, 0, Math.min(4, data.length), StandardCharsets.ISO_8859_1);
        if (start.startsWith("#PES")) {
            return " (it looks like a PES file)";
        }
        if (start.startsWith("#PEC")) {
            return " (it looks like a PEC file)";
        }
        if (data.length >= 4 && (data[0] & 0xFF) == 0xD0 && (data[1] & 0xFF) == 0xCF) {
            return " (it looks like an EMB or other Office-style file)";
        }
        return "";
    }

}
