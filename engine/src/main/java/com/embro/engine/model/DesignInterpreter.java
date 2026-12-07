package com.embro.engine.model;

import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstRecord;
import com.embro.engine.dst.RecordType;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns raw DST records into events: trims, sequin drops and colour stops (spec: Edge cases,
 * "Trim and sequin codes").
 * <p>
 * Rules, in order, for each run of consecutive jump records:
 * <ol>
 *   <li>In Tajima sequin mode, every jump is a sequin A drop.</li>
 *   <li>A run of {@code trimJumps} or more is one trim.</li>
 *   <li>On a stop marked as a sequin needle, 1 jump is sequin A and 2 jumps are sequin B.</li>
 *   <li>Otherwise each jump is an untrimmed jump (thread stays on the fabric).</li>
 * </ol>
 */
public final class DesignInterpreter {

    private DesignInterpreter() {
    }

    /** Interprets {@code file} with {@code options}. */
    public static Design interpret(DstFile file, InterpretOptions options) {
        List<DstRecord> records = file.records();
        List<StitchEvent> events = new ArrayList<>(records.size());
        List<ColorStop> stops = new ArrayList<>();
        Counter counter = new Counter();

        int x = 0;
        int y = 0;
        int stop = 0;
        int stopStart = 0;
        boolean sequinMode = false;
        boolean stopUsedSequinMode = false;

        int i = 0;
        while (i < records.size()) {
            DstRecord r = records.get(i);
            switch (r.type()) {
                case STITCH -> {
                    events.add(event(counter, EventType.STITCH, x, y, x + r.dx(), y + r.dy(), stop, i, 1));
                    x += r.dx();
                    y += r.dy();
                    i++;
                }
                case JUMP -> {
                    int runEnd = i;
                    while (runEnd < records.size() && records.get(runEnd).type() == RecordType.JUMP) {
                        runEnd++;
                    }
                    int run = runEnd - i;
                    if (sequinMode) {
                        stopUsedSequinMode = true;
                        for (int k = i; k < runEnd; k++) {
                            DstRecord j = records.get(k);
                            events.add(event(counter, EventType.SEQUIN_A, x, y, x + j.dx(), y + j.dy(), stop, k, 1));
                            x += j.dx();
                            y += j.dy();
                        }
                    } else {
                        int tx = x;
                        int ty = y;
                        for (int k = i; k < runEnd; k++) {
                            tx += records.get(k).dx();
                            ty += records.get(k).dy();
                        }
                        boolean sequinStop = options.sequinStops().contains(stop);
                        if (run >= options.trimJumps()) {
                            events.add(event(counter, EventType.TRIM, x, y, tx, ty, stop, i, run));
                            x = tx;
                            y = ty;
                        } else if (sequinStop && run <= 2) {
                            EventType t = run == 1 ? EventType.SEQUIN_A : EventType.SEQUIN_B;
                            events.add(event(counter, t, x, y, tx, ty, stop, i, run));
                            x = tx;
                            y = ty;
                        } else {
                            for (int k = i; k < runEnd; k++) {
                                DstRecord j = records.get(k);
                                events.add(event(counter, EventType.JUMP, x, y, x + j.dx(), y + j.dy(), stop, k, 1));
                                x += j.dx();
                                y += j.dy();
                            }
                        }
                    }
                    i = runEnd;
                }
                case COLOR_CHANGE -> {
                    stops.add(stop(stop, stopStart, events, options, stopUsedSequinMode));
                    events.add(event(counter, EventType.COLOR_CHANGE, x, y, x + r.dx(), y + r.dy(), stop, i, 1));
                    x += r.dx();
                    y += r.dy();
                    stop++;
                    stopStart = events.size();
                    stopUsedSequinMode = false;
                    i++;
                }
                case SEQUIN_MODE -> {
                    x += r.dx();
                    y += r.dy();
                    sequinMode = !sequinMode;
                    i++;
                }
                case END -> {
                    events.add(event(counter, EventType.END, x, y, x, y, stop, i, 1));
                    i = records.size();
                }
                default -> throw new IllegalStateException("Unknown record type " + r.type());
            }
        }
        int lastEnd = events.isEmpty() || events.get(events.size() - 1).type() != EventType.END
                ? events.size() : events.size() - 1;
        stops.add(stopUntil(stop, stopStart, lastEnd, events, options, stopUsedSequinMode));
        return new Design(file.header().label(), events, stops);
    }

    private static ColorStop stop(int index, int start, List<StitchEvent> events,
                                  InterpretOptions options, boolean usedSequinMode) {
        return stopUntil(index, start, events.size(), events, options, usedSequinMode);
    }

    private static ColorStop stopUntil(int index, int start, int end, List<StitchEvent> events,
                                       InterpretOptions options, boolean usedSequinMode) {
        int stitches = 0;
        int sequins = 0;
        int trims = 0;
        for (int k = start; k < end; k++) {
            switch (events.get(k).type()) {
                case STITCH -> stitches++;
                case SEQUIN_A, SEQUIN_B -> sequins++;
                case TRIM -> trims++;
                default -> {
                    // not counted per stop
                }
            }
        }
        boolean sequin = options.sequinStops().contains(index) || usedSequinMode;
        return new ColorStop(index, start, end, stitches, sequins, trims, sequin);
    }

    private static StitchEvent event(Counter c, EventType type, int fx, int fy, int x, int y,
                                     int stop, int firstRecord, int count) {
        return new StitchEvent(++c.n, type, fx, fy, x, y, stop, firstRecord, count);
    }

    private static final class Counter {
        private int n;
    }
}
