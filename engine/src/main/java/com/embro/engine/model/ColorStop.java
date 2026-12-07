package com.embro.engine.model;

/**
 * One colour stop: everything sewn between two colour changes.
 *
 * @param index       0-based stop number (shown to the user as 1-based)
 * @param firstEvent  index in {@link Design#events()} of the first event of the stop
 * @param endEvent    index just after the last event of the stop
 * @param stitches    number of {@link EventType#STITCH} events
 * @param sequinDrops number of sequin events (A and B)
 * @param trims       number of trims
 * @param sequin      true when the user marked this stop as a sequin needle, or the file uses Tajima sequin mode in it
 */
public record ColorStop(int index, int firstEvent, int endEvent, int stitches, int sequinDrops,
                        int trims, boolean sequin) {

    /** True when nothing is sewn or dropped in this stop (spec edge case: empty colour stop). */
    public boolean isEmpty() {
        return stitches == 0 && sequinDrops == 0;
    }
}
