package com.embro.engine.dst;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * Writes DST files. Used by the engine later and by the round-trip tests now.
 * <p>
 * The caller gives the records; the writer adds the header (with the real counts and
 * extents) and an end record if the list does not already end with one.
 */
public final class DstWriter {

    private DstWriter() {
    }

    /** Builds the bytes of a DST file. */
    public static byte[] write(String label, List<DstRecord> records) {
        int x = 0;
        int y = 0;
        int minX = 0;
        int maxX = 0;
        int minY = 0;
        int maxY = 0;
        int colors = 0;
        for (DstRecord r : records) {
            x += r.dx();
            y += r.dy();
            if (r.type() == RecordType.STITCH || r.type() == RecordType.JUMP) {
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
            if (r.type() == RecordType.COLOR_CHANGE) {
                colors++;
            }
        }
        boolean hasEnd = !records.isEmpty() && records.get(records.size() - 1).type() == RecordType.END;
        int count = records.size() + (hasEnd ? 0 : 1);
        // Screen y grows downwards; DST +Y is upwards, so the y extents swap.
        byte[] header = DstHeader.build(label, count, colors, maxX, -minX, -minY, maxY, x, -y);

        ByteArrayOutputStream out = new ByteArrayOutputStream(DstHeader.SIZE + count * DstCodec.RECORD_SIZE);
        out.writeBytes(header);
        for (DstRecord r : records) {
            out.writeBytes(DstCodec.encode(r));
        }
        if (!hasEnd) {
            out.writeBytes(DstCodec.encode(DstRecord.end()));
        }
        return out.toByteArray();
    }
}
