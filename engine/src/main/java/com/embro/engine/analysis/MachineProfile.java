package com.embro.engine.analysis;

/**
 * A trader's machine, entered by hand in Phase 1 (spec: Machine profile check).
 *
 * @param name              short name, e.g. "Machine A"
 * @param heads             number of heads
 * @param headIntervalMm    distance between heads, mm
 * @param needles           needles per head
 * @param sequinNeedles     how many of those needles carry sequin feeders
 * @param frameTravelXMm    frame travel left to right, mm
 * @param frameTravelYMm    frame travel front to back, mm
 * @param trimJumps         jump records in a row that the machine reads as a trim
 */
public record MachineProfile(String name, int heads, double headIntervalMm, int needles, int sequinNeedles,
                             double frameTravelXMm, double frameTravelYMm, int trimJumps) {

    public MachineProfile {
        if (needles < 1 || sequinNeedles < 0 || sequinNeedles > needles) {
            throw new IllegalArgumentException("needles must be at least 1 and sequin needles between 0 and needles");
        }
        if (headIntervalMm <= 0 || frameTravelXMm <= 0 || frameTravelYMm <= 0 || trimJumps < 1) {
            throw new IllegalArgumentException("sizes must be positive and trimJumps at least 1");
        }
    }

    /** Needles left for thread colours. */
    public int threadNeedles() {
        return needles - sequinNeedles;
    }
}
