package com.embro.engine.model;

/**
 * One event of the design, with absolute positions in 0.1 mm (x right, y down).
 *
 * @param number      1-based number, as shown to the user ("stitch #2,876")
 * @param type        what happens
 * @param fromX       position before the event
 * @param fromY       position before the event
 * @param x           position after the event
 * @param y           position after the event
 * @param colorStop   0-based colour stop the event belongs to
 * @param firstRecord index of the first DST record behind this event
 * @param recordCount number of DST records behind this event (a trim is usually 3 or more)
 */
public record StitchEvent(int number, EventType type, int fromX, int fromY, int x, int y,
                          int colorStop, int firstRecord, int recordCount) {

    /** Length of the move in 0.1 mm. */
    public double length() {
        return Math.hypot(x - fromX, y - fromY);
    }

    /** Length of the move in mm. */
    public double lengthMm() {
        return length() / 10.0;
    }
}
