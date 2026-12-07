package com.embro.engine.dst;

/**
 * One DST record: a move of {@code dx}, {@code dy} (in 0.1 mm) and what happens there.
 * <p>
 * Coordinates use screen direction: x grows to the right, y grows downwards. The DST file
 * stores y the other way up; the codec flips it.
 *
 * @param dx   movement along x in 0.1 mm, -121 to +121
 * @param dy   movement along y in 0.1 mm, -121 to +121 (screen direction)
 * @param type what the record does
 */
public record DstRecord(int dx, int dy, RecordType type) {

    /** Largest movement one record can hold, in 0.1 mm (12.1 mm). */
    public static final int MAX_STEP = 121;

    public DstRecord {
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        if (Math.abs(dx) > MAX_STEP || Math.abs(dy) > MAX_STEP) {
            throw new IllegalArgumentException(
                    "A DST record can move at most 12.1 mm; got dx=" + dx + ", dy=" + dy);
        }
    }

    public static DstRecord stitch(int dx, int dy) {
        return new DstRecord(dx, dy, RecordType.STITCH);
    }

    public static DstRecord jump(int dx, int dy) {
        return new DstRecord(dx, dy, RecordType.JUMP);
    }

    public static DstRecord colorChange() {
        return new DstRecord(0, 0, RecordType.COLOR_CHANGE);
    }

    public static DstRecord end() {
        return new DstRecord(0, 0, RecordType.END);
    }
}
