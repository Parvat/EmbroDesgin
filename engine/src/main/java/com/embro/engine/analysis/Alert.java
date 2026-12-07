package com.embro.engine.analysis;

/**
 * One alert in the checks list (spec: Alerts list).
 *
 * @param check       which check raised it
 * @param severity    error or warning
 * @param title       what, with the measured value, e.g. "Short stitches under 0.3 mm ×14"
 * @param where       stitch number or range and needle, e.g. "#6,031–6,058 · colour 3"; empty for whole-file alerts
 * @param why         why it matters, in plain words
 * @param firstNumber first event number involved (1-based), or 0 for whole-file alerts
 * @param lastNumber  last event number involved, or 0
 * @param count       how many problems this alert groups (1 or more)
 * @param measured    worst measured value in the group (unit depends on the check)
 * @param limit       the limit it was compared with
 * @param xMm         where to zoom, x in mm
 * @param yMm         where to zoom, y in mm
 */
public record Alert(CheckId check, Severity severity, String title, String where, String why,
                    int firstNumber, int lastNumber, int count, double measured, double limit,
                    double xMm, double yMm) {
}
