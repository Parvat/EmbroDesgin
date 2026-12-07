package com.embro.engine.model;

/**
 * What the machine does at one point of the design, after DST records are interpreted.
 * Unlike DST records, trims and sequin drops are their own events here.
 */
public enum EventType {
    /** Needle goes down. */
    STITCH,
    /** Frame moves without sewing and without cutting the thread (thread lies on the fabric). */
    JUMP,
    /** Thread is cut, then the frame moves. Built from a run of jump records (spec: 3 or more by default). */
    TRIM,
    /** Machine stops and changes needle. */
    COLOR_CHANGE,
    /** Sequin of feeder A dropped (Dahao: 1 jump on a sequin stop; Tajima: jump in sequin mode). */
    SEQUIN_A,
    /** Sequin of feeder B dropped (Dahao: 2 jumps on a sequin stop). */
    SEQUIN_B,
    /** End of the design. */
    END
}
