package com.embro.engine.model;

import java.util.List;

/**
 * A design ready for analysis: interpreted events and colour stops.
 *
 * @param label  design name from the file
 * @param events events in sewing order
 * @param stops  colour stops in sewing order (at least one)
 */
public record Design(String label, List<StitchEvent> events, List<ColorStop> stops) {

    public Design {
        events = List.copyOf(events);
        stops = List.copyOf(stops);
    }

    /** Number of needle-down stitches. */
    public int stitchCount() {
        return count(EventType.STITCH);
    }

    /** Number of trims. */
    public int trimCount() {
        return count(EventType.TRIM);
    }

    /** Number of untrimmed jumps. */
    public int jumpCount() {
        return count(EventType.JUMP);
    }

    /** Number of colour changes. */
    public int colorChangeCount() {
        return count(EventType.COLOR_CHANGE);
    }

    /** Number of sequin drops, A and B together. */
    public int sequinCount() {
        return count(EventType.SEQUIN_A) + count(EventType.SEQUIN_B);
    }

    /**
     * Extent of everything sewn or dropped, as {minX, minY, maxX, maxY} in 0.1 mm,
     * or all zeros when nothing is sewn.
     */
    public int[] bounds() {
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (StitchEvent e : events) {
            if (e.type() == EventType.STITCH || e.type() == EventType.SEQUIN_A || e.type() == EventType.SEQUIN_B) {
                minX = Math.min(minX, Math.min(e.fromX(), e.x()));
                minY = Math.min(minY, Math.min(e.fromY(), e.y()));
                maxX = Math.max(maxX, Math.max(e.fromX(), e.x()));
                maxY = Math.max(maxY, Math.max(e.fromY(), e.y()));
            }
        }
        if (minX == Integer.MAX_VALUE) {
            return new int[]{0, 0, 0, 0};
        }
        return new int[]{minX, minY, maxX, maxY};
    }

    private int count(EventType type) {
        int n = 0;
        for (StitchEvent e : events) {
            if (e.type() == type) {
                n++;
            }
        }
        return n;
    }
}
