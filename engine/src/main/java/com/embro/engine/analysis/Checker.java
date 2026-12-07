package com.embro.engine.analysis;

import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstRecord;
import com.embro.engine.dst.ReadIssue;
import com.embro.engine.dst.RecordType;
import com.embro.engine.model.ColorStop;
import com.embro.engine.model.Design;
import com.embro.engine.model.EventType;
import com.embro.engine.model.StitchEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Runs checks C1 to C12 (spec: Checks and alerts).
 */
public final class Checker {

    /** Problems this close (in 0.1 mm) or this close in stitch number are grouped into one alert. */
    static final double GROUP_DISTANCE = 20;
    static final int GROUP_NUMBER_GAP = 2;

    /**
     * Thread colours set by the user, one key per colour stop (any string, e.g. "#C89B3C" or "Gold");
     * {@code null} when not set.
     */
    public record Input(DstFile file, Design design, MachineProfile profile, Limits limits, List<String> stopColors) {
        public Input {
            Objects.requireNonNull(file);
            Objects.requireNonNull(design);
            limits = limits == null ? Limits.DEFAULT : limits;
        }
    }

    private final Input in;
    private final List<StitchEvent> ev;
    private final StitchClassifier.Result types;
    private final List<Alert> alerts = new ArrayList<>();
    private final List<CheckStatus> statuses = new ArrayList<>();

    private Checker(Input in) {
        this.in = in;
        this.ev = in.design().events();
        this.types = StitchClassifier.classify(in.design(), in.limits().tieRadiusMm());
    }

    /** Runs every check. */
    public static CheckReport run(Input in) {
        Checker c = new Checker(in);
        c.c1();
        c.c2();
        c.c3();
        c.c4();
        c.c5();
        c.c6();
        c.c7();
        c.c8();
        c.c9();
        c.c10();
        c.c11();
        c.c12();
        return new CheckReport(c.alerts, c.statuses);
    }

    /** Stitch types, for the summary and the stitch details panel. */
    public static StitchClassifier.Result classify(Design design, Limits limits) {
        return StitchClassifier.classify(design, (limits == null ? Limits.DEFAULT : limits).tieRadiusMm());
    }

    // ---- C1 file reads cleanly -------------------------------------------------------------

    private void c1() {
        int before = alerts.size();
        for (ReadIssue issue : in.file().issues()) {
            String title = switch (issue.kind()) {
                case NO_END -> "File ends early";
                case TRAILING_BYTES -> "Stray bytes at the end of the file";
                case DATA_AFTER_END -> "Data after the end mark";
            };
            whole(CheckId.C1, Severity.ERROR, title,
                    issue.message() + " The machine may refuse the file or stop mid-design.");
        }
        if (in.design().stitchCount() == 0) {
            whole(CheckId.C1, Severity.ERROR, "No stitches", "The file has no stitches to sew.");
        }
        status(CheckId.C1, before, "File reads cleanly (" + fmt(in.file().records().size()) + " records)");
    }

    // ---- C2 header matches content ---------------------------------------------------------

    private void c2() {
        int before = alerts.size();
        var h = in.file().header();
        List<DstRecord> recs = in.file().records();
        List<String> wrong = new ArrayList<>();
        int n = recs.size();
        if (h.stitchCount() != n && h.stitchCount() != n - 1 && h.stitchCount() != n + 1) {
            wrong.add("records " + headerValue(h.stitchCount()) + " vs " + fmt(n));
        }
        int colors = (int) recs.stream().filter(r -> r.type() == RecordType.COLOR_CHANGE).count();
        if (h.colorCount() != colors) {
            wrong.add("colour changes " + headerValue(h.colorCount()) + " vs " + colors);
        }
        int x = 0;
        int y = 0;
        int minX = 0;
        int maxX = 0;
        int minY = 0;
        int maxY = 0;
        for (DstRecord r : recs) {
            x += r.dx();
            y += r.dy();
            if (r.type() == RecordType.STITCH || r.type() == RecordType.JUMP) {
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
        }
        // screen y grows down; the header's +Y is upwards
        extent(wrong, "+X", h.plusX(), maxX);
        extent(wrong, "-X", h.minusX(), -minX);
        extent(wrong, "+Y", h.plusY(), -minY);
        extent(wrong, "-Y", h.minusY(), maxY);
        if (!wrong.isEmpty()) {
            whole(CheckId.C2, Severity.WARNING, "Header doesn't match the stitches: " + String.join("; ", wrong),
                    "Some machine controllers show the wrong size or count. Re-export the file if the machine complains.");
        }
        status(CheckId.C2, before, "Header matches the stitches");
    }

    private static void extent(List<String> wrong, String key, int header, int actual) {
        if (Math.abs(header - actual) > 1) {
            wrong.add("size " + key + " " + headerValue(header) + " vs " + actual);
        }
    }

    private static String headerValue(int v) {
        return v < 0 ? "missing" : fmt(v);
    }

    // ---- C3 width vs head interval, C4 size vs frame travel --------------------------------

    private void c3() {
        MachineProfile p = in.profile();
        if (p == null) {
            notRun(CheckId.C3, "Needs machine profile");
            return;
        }
        int before = alerts.size();
        double width = widthMm();
        if (width > p.headIntervalMm()) {
            whole(CheckId.C3, Severity.ERROR, String.format("Width %.1f mm is wider than the head interval %s mm",
                            width, num(p.headIntervalMm())),
                    "Repeats on neighbouring heads will overlap.", width, p.headIntervalMm());
        } else if (p.headIntervalMm() - width < in.limits().joinGapMm()) {
            whole(CheckId.C3, Severity.WARNING, String.format("Width %.1f mm = head interval %s mm",
                            width, num(p.headIntervalMm())),
                    "Edges meet with no gap allowance; a small shift shows as an overlap or gap at the join.",
                    width, p.headIntervalMm());
        }
        status(CheckId.C3, before, String.format("Width %.1f mm fits head interval %s mm", width, num(p.headIntervalMm())));
    }

    private void c4() {
        MachineProfile p = in.profile();
        if (p == null) {
            notRun(CheckId.C4, "Needs machine profile");
            return;
        }
        int before = alerts.size();
        double w = widthMm();
        double h = heightMm();
        if (w > p.frameTravelXMm() || h > p.frameTravelYMm()) {
            whole(CheckId.C4, Severity.ERROR, String.format("Size %.1f × %.1f mm is larger than frame travel %s × %s mm",
                            w, h, num(p.frameTravelXMm()), num(p.frameTravelYMm())),
                    "The frame will hit its limit.", Math.max(w, h), Math.max(p.frameTravelXMm(), p.frameTravelYMm()));
        }
        status(CheckId.C4, before, String.format("Size %.1f × %.1f mm fits frame travel %s × %s mm",
                w, h, num(p.frameTravelXMm()), num(p.frameTravelYMm())));
    }

    // ---- C5 colours vs free needles -------------------------------------------------------

    private void c5() {
        MachineProfile p = in.profile();
        if (p == null) {
            notRun(CheckId.C5, "Needs machine profile");
            return;
        }
        int before = alerts.size();
        List<ColorStop> stops = in.design().stops();
        boolean known = in.stopColors() != null && in.stopColors().size() == stops.size();
        int colours;
        if (known) {
            var keys = new HashSet<String>();
            for (ColorStop s : stops) {
                if (!s.isEmpty() && !s.sequin()) {
                    keys.add(in.stopColors().get(s.index()));
                }
            }
            colours = keys.size();
        } else {
            colours = (int) stops.stream().filter(s -> !s.isEmpty() && !s.sequin()).count();
        }
        if (colours > p.threadNeedles()) {
            if (known) {
                whole(CheckId.C5, Severity.ERROR, colours + " thread colours but only " + p.threadNeedles()
                        + " thread needles", "The design can't be set up on this machine.", colours, p.threadNeedles());
            } else {
                whole(CheckId.C5, Severity.WARNING, colours + " colour stops but only " + p.threadNeedles()
                                + " thread needles",
                        "Set the thread colours: if some stops use the same colour, they can share a needle.",
                        colours, p.threadNeedles());
            }
        }
        status(CheckId.C5, before, colours + (known ? " thread colours, " : " colour stops, ")
                + p.threadNeedles() + " thread needles");
    }

    // ---- C6 short stitches, C7 long stitches -----------------------------------------------

    private void c6() {
        int before = alerts.size();
        double err = in.limits().shortErrorMm() * 10;
        double warn = in.limits().shortWarnMm() * 10;
        List<Hit> hits = new ArrayList<>();
        double shortest = Double.MAX_VALUE;
        for (int i = 0; i < ev.size(); i++) {
            if (types.type(i) == StitchType.NONE || types.type(i) == StitchType.TIE) {
                continue;
            }
            double len = ev.get(i).length();
            shortest = Math.min(shortest, len);
            if (len < err) {
                hits.add(new Hit(i, Severity.ERROR, len));
            } else if (len < warn) {
                hits.add(new Hit(i, Severity.WARNING, len));
            }
        }
        for (List<Hit> g : group(hits)) {
            Severity sev = g.get(0).severity;
            double worst = g.stream().mapToDouble(h -> h.value).min().orElse(0) / 10;
            double limit = sev == Severity.ERROR ? in.limits().shortErrorMm() : in.limits().shortWarnMm();
            String title = g.size() == 1
                    ? String.format("Short stitch %.2f mm", worst)
                    : String.format("Short stitches under %s mm ×%d", num(limit), g.size());
            add(CheckId.C6, sev, title, "Thread breaks and bird's nests.", g, worst, limit);
        }
        status(CheckId.C6, before, shortest == Double.MAX_VALUE ? "No stitches to check"
                : String.format("Shortest stitch %.2f mm (limit %s)", shortest / 10, num(in.limits().shortErrorMm())));
    }

    private void c7() {
        int before = alerts.size();
        double warn = in.limits().longWarnMm() * 10;
        List<Hit> hits = new ArrayList<>();
        double longest = 0;
        for (int i = 0; i < ev.size(); i++) {
            if (types.type(i) == StitchType.NONE) {
                continue;
            }
            double len = ev.get(i).length();
            longest = Math.max(longest, len);
            if (len > warn) {
                hits.add(new Hit(i, Severity.WARNING, len));
            }
        }
        for (List<Hit> g : group(hits)) {
            double worst = g.stream().mapToDouble(h -> h.value).max().orElse(0) / 10;
            String title = g.size() == 1
                    ? String.format("Long stitch %.1f mm", worst)
                    : String.format("Long stitches over %s mm ×%d (longest %.1f mm)", num(in.limits().longWarnMm()), g.size(), worst);
            add(CheckId.C7, Severity.WARNING, title, "Snags and loops.", g, worst, in.limits().longWarnMm());
        }
        status(CheckId.C7, before, String.format("Longest stitch %.1f mm (limit %s)", longest / 10, num(in.limits().longWarnMm())));
    }

    // ---- C8 density ----------------------------------------------------------------------

    private void c8() {
        int before = alerts.size();
        final int radius = 5; // 0.5 mm: a circle 1 mm across, centred on a needle hit
        Map<Long, List<Integer>> grid = new HashMap<>();
        List<Integer> points = new ArrayList<>();
        for (int i = 0; i < ev.size(); i++) {
            if (ev.get(i).type() == EventType.STITCH) {
                points.add(i);
                grid.computeIfAbsent(cell(ev.get(i).x(), ev.get(i).y(), radius), k -> new ArrayList<>()).add(i);
            }
        }
        List<Hit> hits = new ArrayList<>();
        int most = 0;
        for (int i : points) {
            StitchEvent e = ev.get(i);
            int cx = Math.floorDiv(e.x(), radius);
            int cy = Math.floorDiv(e.y(), radius);
            int count = 0;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    List<Integer> bucket = grid.get(key(cx + dx, cy + dy));
                    if (bucket == null) {
                        continue;
                    }
                    for (int j : bucket) {
                        StitchEvent o = ev.get(j);
                        if (Math.hypot(o.x() - e.x(), o.y() - e.y()) <= radius) {
                            count++;
                        }
                    }
                }
            }
            most = Math.max(most, count);
            if (count > in.limits().densityError()) {
                hits.add(new Hit(i, Severity.ERROR, count));
            } else if (count > in.limits().densityWarn()) {
                hits.add(new Hit(i, Severity.WARNING, count));
            }
        }
        for (List<Hit> g : group(hits)) {
            Severity sev = g.get(0).severity;
            int worst = (int) g.stream().mapToDouble(h -> h.value).max().orElse(0);
            int limit = sev == Severity.ERROR ? in.limits().densityError() : in.limits().densityWarn();
            add(CheckId.C8, sev, "Density " + worst + " hits per 1 mm (limit " + limit + ")",
                    "Needle breaks, holes and puckering.", g, worst, limit);
        }
        status(CheckId.C8, before, "Most needle hits in 1 mm: " + most + " (limit " + in.limits().densityWarn() + ")");
    }

    private static long cell(int x, int y, int size) {
        return key(Math.floorDiv(x, size), Math.floorDiv(y, size));
    }

    private static long key(int cx, int cy) {
        return ((long) cx << 32) ^ (cy & 0xFFFFFFFFL);
    }

    // ---- C9 untrimmed jumps ----------------------------------------------------------------

    private void c9() {
        int before = alerts.size();
        int firstStitch = -1;
        int lastStitch = -1;
        for (int i = 0; i < ev.size(); i++) {
            if (ev.get(i).type() == EventType.STITCH) {
                if (firstStitch < 0) {
                    firstStitch = i;
                }
                lastStitch = i;
            }
        }
        double longest = 0;
        int i = firstStitch < 0 ? ev.size() : firstStitch;
        while (i < lastStitch) {
            if (ev.get(i).type() != EventType.JUMP) {
                i++;
                continue;
            }
            int s = i;
            while (i < lastStitch && ev.get(i).type() == EventType.JUMP) {
                i++;
            }
            StitchEvent a = ev.get(s);
            StitchEvent b = ev.get(i - 1);
            double len = Math.hypot(b.x() - a.fromX(), b.y() - a.fromY()) / 10;
            longest = Math.max(longest, len);
            Severity sev = len > in.limits().jumpErrorMm() ? Severity.ERROR
                    : len >= in.limits().jumpWarnMm() ? Severity.WARNING : null;
            if (sev != null) {
                List<Hit> g = new ArrayList<>();
                for (int k = s; k < i; k++) {
                    g.add(new Hit(k, sev, len));
                }
                double limit = sev == Severity.ERROR ? in.limits().jumpErrorMm() : in.limits().jumpWarnMm();
                add(CheckId.C9, sev, String.format("Untrimmed jump %.1f mm", len),
                        "Loose thread lies on the fabric.", g, len, limit);
            }
        }
        status(CheckId.C9, before, longest == 0 ? "No untrimmed jumps"
                : String.format("Longest untrimmed jump %.1f mm (limit %s)", longest, num(in.limits().jumpWarnMm())));
    }

    // ---- C10 tie-in and tie-off at trims ---------------------------------------------------

    private void c10() {
        int before = alerts.size();
        double r = in.limits().tieRadiusMm() * 10;
        int trims = 0;
        for (int i = 0; i < ev.size(); i++) {
            StitchEvent t = ev.get(i);
            if (t.type() != EventType.TRIM) {
                continue;
            }
            boolean hasBefore = i >= 1 && ev.get(i - 1).type() == EventType.STITCH;
            boolean hasAfter = i + 1 < ev.size() && ev.get(i + 1).type() == EventType.STITCH;
            if (!hasBefore && !hasAfter) {
                continue;
            }
            trims++;
            boolean tieOff = !hasBefore || locked(i - 1, i - 2, t.fromX(), t.fromY(), r);
            boolean tieIn = !hasAfter || locked(i + 1, i + 2, t.x(), t.y(), r);
            if (!tieOff || !tieIn) {
                String title = !tieOff && !tieIn ? "No tie-off or tie-in at trim"
                        : !tieOff ? "No tie-off before trim" : "No tie-in after trim";
                add(CheckId.C10, Severity.WARNING, title, "Thread pulls out after the trim.",
                        List.of(new Hit(i, Severity.WARNING, 0)), 0, in.limits().tieRadiusMm());
            }
        }
        status(CheckId.C10, before, trims == 0 ? "No trims" : "All " + fmt(trims) + " trims have tie-in and tie-off");
    }

    /** True when the two stitches at {@code a} and {@code b} are short and stay near the trim point. */
    private boolean locked(int a, int b, int px, int py, double r) {
        for (int k : new int[]{a, b}) {
            if (k < 0 || k >= ev.size() || ev.get(k).type() != EventType.STITCH) {
                return false;
            }
            StitchEvent e = ev.get(k);
            if (e.length() > r || Math.hypot(e.x() - px, e.y() - py) > r || Math.hypot(e.fromX() - px, e.fromY() - py) > r) {
                return false;
            }
        }
        return true;
    }

    // ---- C11 colour stops -----------------------------------------------------------------

    private void c11() {
        int before = alerts.size();
        List<ColorStop> stops = in.design().stops();
        for (ColorStop s : stops) {
            if (s.isEmpty() && stops.size() > 1) {
                int n = s.firstEvent() < ev.size() ? ev.get(s.firstEvent()).number() : ev.isEmpty() ? 0 : ev.get(ev.size() - 1).number();
                int at = Math.max(0, s.firstEvent() - 1);
                StitchEvent near = ev.isEmpty() ? null : ev.get(Math.min(at, ev.size() - 1));
                alerts.add(new Alert(CheckId.C11, Severity.WARNING, "Empty colour stop (colour " + (s.index() + 1) + ")",
                        "#" + fmt(n) + " · colour " + (s.index() + 1),
                        "The machine stops for a colour that sews nothing.", n, n, 1, 0, 0,
                        near == null ? 0 : near.x() / 10.0, near == null ? 0 : near.y() / 10.0));
            }
        }
        boolean known = in.stopColors() != null && in.stopColors().size() == stops.size();
        if (known) {
            ColorStop prev = null;
            for (ColorStop s : stops) {
                if (s.isEmpty()) {
                    continue;
                }
                if (prev != null && Objects.equals(in.stopColors().get(prev.index()), in.stopColors().get(s.index()))) {
                    StitchEvent change = ev.get(s.firstEvent() - 1);
                    alerts.add(new Alert(CheckId.C11, Severity.WARNING, "Same colour twice in a row (colours "
                            + (prev.index() + 1) + " and " + (s.index() + 1) + ")",
                            "#" + fmt(change.number()) + " · colour " + (s.index() + 1),
                            "Needless machine stop.", change.number(), change.number(), 1, 0, 0,
                            change.x() / 10.0, change.y() / 10.0));
                }
                prev = s;
            }
        }
        status(CheckId.C11, before, known ? "No empty or repeated colour stops"
                : "No empty colour stops (set thread colours to check repeats)");
    }

    // ---- C12 wide satin --------------------------------------------------------------------

    private void c12() {
        int before = alerts.size();
        double widest = 0;
        for (StitchClassifier.SatinColumn col : types.satinColumns()) {
            double width = col.medianLength() / 10;
            widest = Math.max(widest, width);
            if (width > in.limits().satinSplitMm()) {
                List<Hit> g = new ArrayList<>();
                for (int k = col.first(); k < col.endExclusive(); k++) {
                    g.add(new Hit(k, Severity.WARNING, width));
                }
                add(CheckId.C12, Severity.WARNING, String.format("Satin column %.1f mm wide with no split", width),
                        "Long floats snag and lift.", g, width, in.limits().satinSplitMm());
            }
        }
        status(CheckId.C12, before, types.satinColumns().isEmpty() ? "No satin columns found"
                : String.format("Widest satin %.1f mm (limit %s)", widest, num(in.limits().satinSplitMm())));
    }

    // ---- helpers ---------------------------------------------------------------------------

    private record Hit(int index, Severity severity, double value) {
    }

    /** Groups problems of the same severity that are next to each other (spec: Alerts list). */
    private List<List<Hit>> group(List<Hit> hits) {
        List<List<Hit>> groups = new ArrayList<>();
        for (Severity sev : Severity.values()) {
            List<Hit> cur = null;
            for (Hit h : hits) {
                if (h.severity != sev) {
                    continue;
                }
                if (cur != null) {
                    StitchEvent a = ev.get(cur.get(cur.size() - 1).index);
                    StitchEvent b = ev.get(h.index);
                    boolean near = b.number() - a.number() <= GROUP_NUMBER_GAP
                            || Math.hypot(b.x() - a.x(), b.y() - a.y()) <= GROUP_DISTANCE;
                    if (near) {
                        cur.add(h);
                        continue;
                    }
                }
                cur = new ArrayList<>();
                cur.add(h);
                groups.add(cur);
            }
        }
        return groups;
    }

    private void add(CheckId id, Severity sev, String title, String why, List<Hit> g, double measured, double limit) {
        StitchEvent first = ev.get(g.get(0).index);
        StitchEvent last = ev.get(g.get(g.size() - 1).index);
        String range = first.number() == last.number() ? "#" + fmt(first.number())
                : "#" + fmt(first.number()) + "–" + fmt(last.number());
        String where = range + " · colour " + (first.colorStop() + 1);
        alerts.add(new Alert(id, sev, title, where, why, first.number(), last.number(), g.size(),
                measured, limit, first.x() / 10.0, first.y() / 10.0));
    }

    private void whole(CheckId id, Severity sev, String title, String why) {
        whole(id, sev, title, why, 0, 0);
    }

    private void whole(CheckId id, Severity sev, String title, String why, double measured, double limit) {
        alerts.add(new Alert(id, sev, title, "", why, 0, 0, 1, measured, limit, 0, 0));
    }

    private void status(CheckId id, int alertsBefore, String passedSummary) {
        boolean raised = alerts.size() > alertsBefore;
        statuses.add(new CheckStatus(id, raised ? CheckStatus.State.ALERTS : CheckStatus.State.PASSED, passedSummary));
    }

    private void notRun(CheckId id, String why) {
        statuses.add(new CheckStatus(id, CheckStatus.State.NOT_RUN, why));
    }

    private double widthMm() {
        int[] b = in.design().bounds();
        return (b[2] - b[0]) / 10.0;
    }

    private double heightMm() {
        int[] b = in.design().bounds();
        return (b[3] - b[1]) / 10.0;
    }

    private static String fmt(int n) {
        return String.format("%,d", n);
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}
