package com.embro.engine.analysis;

/**
 * Outcome of one check, for the passed-checks list.
 *
 * @param check   the check
 * @param state   passed, raised alerts, or could not run
 * @param summary plain-words line with the measured value, e.g. "Longest stitch 6.2 mm (limit 7)"
 */
public record CheckStatus(CheckId check, State state, String summary) {

    /** What happened to the check. */
    public enum State {
        PASSED,
        ALERTS,
        /** Needs information the file doesn't have (machine profile, thread colours). */
        NOT_RUN
    }
}
