package com.embro.engine.analysis;

/** Spec: Severity. */
public enum Severity {
    /** Will break thread or needles, leave loose thread, or not fit the machine. Fix before sending. */
    ERROR,
    /** May cause trouble on some fabrics or machines. Look and decide. */
    WARNING
}
