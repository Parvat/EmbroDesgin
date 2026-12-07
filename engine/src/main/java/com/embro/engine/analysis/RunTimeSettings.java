package com.embro.engine.analysis;

/**
 * Machine speeds used for the run-time estimate (spec: production sheet, run time breakdown).
 * The values are printed with the result, so the trader can see what was assumed.
 *
 * @param stitchesPerMinute   sewing speed for thread stitches
 * @param sequinsPerMinute    sewing speed while dropping sequins (engine rules: at most 850)
 * @param colorChangeSeconds  stop for each colour change
 * @param trimSeconds         time for each trim (spec: 6 to 10 s)
 */
public record RunTimeSettings(int stitchesPerMinute, int sequinsPerMinute, double colorChangeSeconds, double trimSeconds) {

    /** Starting values until the trader's real speeds are known. */
    public static final RunTimeSettings DEFAULT = new RunTimeSettings(850, 600, 10, 8);

    public RunTimeSettings {
        if (stitchesPerMinute <= 0 || sequinsPerMinute <= 0 || colorChangeSeconds < 0 || trimSeconds < 0) {
            throw new IllegalArgumentException("speeds must be positive and times not negative");
        }
    }
}
