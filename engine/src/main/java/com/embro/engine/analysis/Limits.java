package com.embro.engine.analysis;

/**
 * Limits for the checks, in mm unless stated. Defaults are the spec's; fabric presets can tighten them.
 *
 * @param shortErrorMm   C6 error below this stitch length
 * @param shortWarnMm    C6 warning below this stitch length
 * @param longWarnMm     C7 warning above this stitch length
 * @param densityWarn    C8 warning above this many needle hits in a 1 mm circle
 * @param densityError   C8 error above this many
 * @param jumpWarnMm     C9 warning from this untrimmed jump length
 * @param jumpErrorMm    C9 error above this length
 * @param tieRadiusMm    C10 lock stitches must stay within this distance of the trim point
 * @param satinSplitMm   C12 warning when a satin column is wider than this
 * @param joinGapMm      C3 warning when the gap left to the head interval is below this
 */
public record Limits(double shortErrorMm, double shortWarnMm, double longWarnMm,
                     int densityWarn, int densityError, double jumpWarnMm, double jumpErrorMm,
                     double tieRadiusMm, double satinSplitMm, double joinGapMm) {

    /** Spec defaults (Checks and alerts table). */
    public static final Limits DEFAULT = new Limits(0.3, 0.5, 7.0, 8, 12, 2.0, 7.0, 1.5, 7.0, 1.0);
}
