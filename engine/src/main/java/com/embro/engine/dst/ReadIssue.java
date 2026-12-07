package com.embro.engine.dst;

/**
 * Something odd found while reading a file that could still be opened.
 * Check C1 turns these into alerts.
 *
 * @param kind        what was found
 * @param recordIndex index of the record it concerns, 0-based, or -1 for the whole file
 * @param message     plain-words description for the person using the app
 */
public record ReadIssue(Kind kind, int recordIndex, String message) {

    /** The kinds of issue the reader reports. */
    public enum Kind {
        /** No end record: the file was cut off. */
        NO_END,
        /** 1 or 2 stray bytes after the last whole record. */
        TRAILING_BYTES,
        /** Records found after the end record; they are ignored. */
        DATA_AFTER_END
    }
}
