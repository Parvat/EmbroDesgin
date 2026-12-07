package com.embro.engine.dst;

/**
 * Turns one 3-byte DST record into a {@link DstRecord} and back.
 * <p>
 * DST stores dx and dy in balanced ternary: each of the digits 81, 27, 9, 3 and 1 can be
 * +1, 0 or -1, and each sign has its own bit. That is why one record can move at most
 * 81 + 27 + 9 + 3 + 1 = 121 units (12.1 mm). The third byte also holds the record type.
 * Bit layout follows the Tajima format as implemented by pyembroidery, so both readers agree.
 */
public final class DstCodec {

    /** Size of one record in bytes. */
    public static final int RECORD_SIZE = 3;

    private static final int END_MASK = 0b1111_0011;
    private static final int COLOR_MASK = 0b1100_0011;
    private static final int SEQUIN_MASK = 0b0100_0011;
    private static final int JUMP_MASK = 0b1000_0011;

    /*
     * Digit table, one row per ternary digit, largest first:
     * value, byte index and bit for +x, byte index and bit for -x,
     * byte index and bit for +y (file direction), byte index and bit for -y.
     */
    private static final int[][] DIGITS = {
            {81, 2, 2, 2, 3, 2, 5, 2, 4},
            {27, 1, 2, 1, 3, 1, 5, 1, 4},
            {9, 0, 2, 0, 3, 0, 5, 0, 4},
            {3, 1, 0, 1, 1, 1, 7, 1, 6},
            {1, 0, 0, 0, 1, 0, 7, 0, 6},
    };

    private DstCodec() {
    }

    /**
     * Reads the record at {@code offset} in {@code data}.
     *
     * @throws IndexOutOfBoundsException if fewer than 3 bytes remain
     */
    public static DstRecord decode(byte[] data, int offset) {
        int[] b = {data[offset] & 0xFF, data[offset + 1] & 0xFF, data[offset + 2] & 0xFF};
        int dx = 0;
        int fileDy = 0;
        for (int[] d : DIGITS) {
            int v = d[0];
            dx += bit(b, d[1], d[2]) * v - bit(b, d[3], d[4]) * v;
            fileDy += bit(b, d[5], d[6]) * v - bit(b, d[7], d[8]) * v;
        }
        int dy = -fileDy;
        int b2 = b[2];
        RecordType type;
        if ((b2 & END_MASK) == END_MASK) {
            type = RecordType.END;
        } else if ((b2 & COLOR_MASK) == COLOR_MASK) {
            type = RecordType.COLOR_CHANGE;
        } else if ((b2 & SEQUIN_MASK) == SEQUIN_MASK) {
            type = RecordType.SEQUIN_MODE;
        } else if ((b2 & JUMP_MASK) == JUMP_MASK) {
            type = RecordType.JUMP;
        } else {
            type = RecordType.STITCH;
        }
        return new DstRecord(dx, dy, type);
    }

    /** Writes {@code record} as 3 bytes. */
    public static byte[] encode(DstRecord record) {
        int[] b = new int[3];
        switch (record.type()) {
            case END -> b[2] = END_MASK;
            case COLOR_CHANGE -> b[2] = COLOR_MASK;
            case SEQUIN_MODE -> b[2] = SEQUIN_MASK;
            case STITCH, JUMP -> {
                b[2] = 0b0000_0011;
                if (record.type() == RecordType.JUMP) {
                    b[2] |= 0b1000_0000;
                }
                int x = record.dx();
                int y = -record.dy();
                for (int[] d : DIGITS) {
                    int v = d[0];
                    int half = v / 2;
                    if (x > half) {
                        set(b, d[1], d[2]);
                        x -= v;
                    } else if (x < -half) {
                        set(b, d[3], d[4]);
                        x += v;
                    }
                    if (y > half) {
                        set(b, d[5], d[6]);
                        y -= v;
                    } else if (y < -half) {
                        set(b, d[7], d[8]);
                        y += v;
                    }
                }
            }
            default -> throw new IllegalStateException("Unknown type " + record.type());
        }
        return new byte[]{(byte) b[0], (byte) b[1], (byte) b[2]};
    }

    private static int bit(int[] b, int index, int pos) {
        return (b[index] >> pos) & 1;
    }

    private static void set(int[] b, int index, int pos) {
        b[index] |= 1 << pos;
    }
}
