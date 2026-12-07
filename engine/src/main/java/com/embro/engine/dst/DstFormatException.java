package com.embro.engine.dst;

/**
 * Thrown when a file is not a DST at all, so nothing can be opened.
 * The message is written for the person using the app.
 */
public class DstFormatException extends Exception {

    /** Why the file was refused. */
    public enum Reason {
        /** The file has no bytes. */
        EMPTY,
        /** Shorter than a DST header. */
        TOO_SHORT,
        /** The first bytes are not a DST header (for example a PES file renamed to .dst). */
        NO_DST_HEADER,
        /** More stitches than the app accepts. */
        TOO_LARGE
    }

    private final Reason reason;

    public DstFormatException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
