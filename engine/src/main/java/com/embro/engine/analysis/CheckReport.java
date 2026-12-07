package com.embro.engine.analysis;

import java.util.Comparator;
import java.util.List;

/**
 * Result of running every check on a file.
 *
 * @param alerts   errors first, then warnings; within each, by stitch number (spec: Alerts list)
 * @param statuses one status per check, in check order
 */
public record CheckReport(List<Alert> alerts, List<CheckStatus> statuses) {

    /** Spec: File result. */
    public enum Result { PASS, REVIEW, FAIL }

    /** Sort order of the alerts list. */
    static final Comparator<Alert> ORDER = Comparator
            .comparing(Alert::severity)
            .thenComparingInt(Alert::firstNumber)
            .thenComparing(Alert::check);

    public CheckReport {
        alerts = alerts.stream().sorted(ORDER).toList();
        statuses = List.copyOf(statuses);
    }

    public long errorCount() {
        return alerts.stream().filter(a -> a.severity() == Severity.ERROR).count();
    }

    public long warningCount() {
        return alerts.stream().filter(a -> a.severity() == Severity.WARNING).count();
    }

    public long passedCount() {
        return statuses.stream().filter(s -> s.state() == CheckStatus.State.PASSED).count();
    }

    /** Fail with any error; Review with warnings only; Pass with none. */
    public Result result() {
        if (errorCount() > 0) {
            return Result.FAIL;
        }
        return warningCount() > 0 ? Result.REVIEW : Result.PASS;
    }

    /** Status of one check. */
    public CheckStatus status(CheckId id) {
        return statuses.stream().filter(s -> s.check() == id).findFirst().orElseThrow();
    }
}
