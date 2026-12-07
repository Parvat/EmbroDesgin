package com.embro.engine.analysis;

import com.embro.engine.model.Design;
import com.embro.engine.model.EventType;
import com.embro.engine.model.StitchEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Guesses the type of every stitch from its shape. A DST doesn't say whether a stitch is satin,
 * fill or running, so this is always shown as "detected".
 * <ul>
 *   <li><b>Run</b>: a sequence of stitches without other events in between.</li>
 *   <li><b>Tie</b>: up to 3 short stitches (each at most {@code tieRadius}) at the start or end of a run,
 *       staying within {@code tieRadius} of where the run starts or ends.</li>
 *   <li><b>Satin</b>: 5 or more stitches in a row that each turn back (more than 150°) on the one before:
 *       a zigzag across a column.</li>
 *   <li><b>Fill</b>: rows of stitches with sharp turns (more than 60°) at least 3 times in any 21 stitches.</li>
 *   <li><b>Running</b>: everything else.</li>
 * </ul>
 */
public final class StitchClassifier {

    static final int MAX_TIE = 3;
    static final int MIN_SATIN = 5;
    static final double REVERSE_COS = Math.cos(Math.toRadians(150));
    static final double TURN_COS = Math.cos(Math.toRadians(60));
    static final int FILL_WINDOW = 10;
    static final int FILL_TURNS = 3;

    /** One satin column found: event indexes {@code [first, endExclusive)} and its median stitch length in 0.1 mm. */
    public record SatinColumn(int first, int endExclusive, double medianLength) {
    }

    /** Types per event index, plus the satin columns found. */
    public record Result(StitchType[] types, List<SatinColumn> satinColumns) {

        public StitchType type(int eventIndex) {
            return types[eventIndex];
        }

        /** Share of needle-down stitches of {@code type}, 0 to 1; ties count with the stitches around them as running. */
        public double share(StitchType type) {
            int total = 0;
            int n = 0;
            for (StitchType t : types) {
                if (t != StitchType.NONE) {
                    total++;
                    StitchType counted = t == StitchType.TIE ? StitchType.RUN : t;
                    if (counted == type) {
                        n++;
                    }
                }
            }
            return total == 0 ? 0 : (double) n / total;
        }
    }

    private StitchClassifier() {
    }

    public static Result classify(Design design, double tieRadiusMm) {
        List<StitchEvent> ev = design.events();
        StitchType[] types = new StitchType[ev.size()];
        Arrays.fill(types, StitchType.NONE);
        List<SatinColumn> columns = new ArrayList<>();
        double tie = tieRadiusMm * 10;

        int i = 0;
        while (i < ev.size()) {
            if (ev.get(i).type() != EventType.STITCH) {
                i++;
                continue;
            }
            int end = i;
            while (end < ev.size() && ev.get(end).type() == EventType.STITCH) {
                end++;
            }
            classifyRun(ev, i, end, tie, types, columns);
            i = end;
        }
        return new Result(types, columns);
    }

    private static void classifyRun(List<StitchEvent> ev, int start, int end, double tie,
                                    StitchType[] types, List<SatinColumn> columns) {
        // ties at the start
        StitchEvent first = ev.get(start);
        int a = start;
        while (a < end && a - start < MAX_TIE && isTie(ev.get(a), first.fromX(), first.fromY(), tie)) {
            types[a] = StitchType.TIE;
            a++;
        }
        // ties at the end
        StitchEvent last = ev.get(end - 1);
        int b = end;
        while (b > a && end - b < MAX_TIE && isTie(ev.get(b - 1), last.x(), last.y(), tie)) {
            types[b - 1] = StitchType.TIE;
            b--;
        }
        if (a >= b) {
            return;
        }
        // satin: consecutive reversals
        boolean[] reverses = new boolean[b];
        boolean[] turns = new boolean[b];
        for (int k = a + 1; k < b; k++) {
            double c = cosBetween(ev.get(k - 1), ev.get(k));
            reverses[k] = c < REVERSE_COS;
            turns[k] = c < TURN_COS;
        }
        int k = a;
        while (k < b) {
            int s = k;
            int e = k + 1;
            while (e < b && reverses[e]) {
                e++;
            }
            if (e - s >= MIN_SATIN) {
                double[] lengths = new double[e - s];
                for (int m = s; m < e; m++) {
                    types[m] = StitchType.SATIN;
                    lengths[m - s] = ev.get(m).length();
                }
                Arrays.sort(lengths);
                columns.add(new SatinColumn(s, e, lengths[lengths.length / 2]));
            }
            k = e;
        }
        // fill or running for the rest
        for (int m = a; m < b; m++) {
            if (types[m] == StitchType.SATIN) {
                continue;
            }
            int sharp = 0;
            for (int w = Math.max(a + 1, m - FILL_WINDOW); w <= Math.min(b - 1, m + FILL_WINDOW); w++) {
                if (turns[w] && types[w] != StitchType.SATIN) {
                    sharp++;
                }
            }
            types[m] = sharp >= FILL_TURNS ? StitchType.FILL : StitchType.RUN;
        }
    }

    private static boolean isTie(StitchEvent e, int ax, int ay, double tie) {
        return e.length() <= tie
                && Math.hypot(e.x() - ax, e.y() - ay) <= tie
                && Math.hypot(e.fromX() - ax, e.fromY() - ay) <= tie;
    }

    private static double cosBetween(StitchEvent p, StitchEvent q) {
        double ax = p.x() - p.fromX();
        double ay = p.y() - p.fromY();
        double bx = q.x() - q.fromX();
        double by = q.y() - q.fromY();
        double la = Math.hypot(ax, ay);
        double lb = Math.hypot(bx, by);
        if (la == 0 || lb == 0) {
            return 1;
        }
        return (ax * bx + ay * by) / (la * lb);
    }
}
