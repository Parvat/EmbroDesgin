package com.embro.engine.dst;

/**
 * The kind of one 3-byte DST record, exactly as stored in the file.
 * Trims and sequin drops are not record types in DST: they are built from runs of
 * {@link #JUMP} records and are worked out later, by the interpretation step.
 */
public enum RecordType {
    /** Needle goes down at the new position. */
    STITCH,
    /** Frame moves without sewing. */
    JUMP,
    /** Machine stops and changes to the next needle (colour). */
    COLOR_CHANGE,
    /** Turns Tajima sequin mode on or off. */
    SEQUIN_MODE,
    /** End of the design. */
    END
}
