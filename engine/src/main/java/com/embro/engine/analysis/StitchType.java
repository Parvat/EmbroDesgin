package com.embro.engine.analysis;

/** Detected kind of a stitch (spec: "Type, marked as detected"). */
public enum StitchType {
    SATIN, FILL, RUN, TIE,
    /** Not a needle-down stitch (jump, trim, colour change, sequin, end). */
    NONE
}
