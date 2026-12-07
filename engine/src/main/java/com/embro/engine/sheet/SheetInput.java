package com.embro.engine.sheet;

import com.embro.engine.analysis.CheckReport;
import com.embro.engine.analysis.MachineProfile;
import com.embro.engine.analysis.RunTimeSettings;
import com.embro.engine.analysis.Summary;
import com.embro.engine.model.Design;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Everything the production sheet prints (spec: Production sheet PDF).
 *
 * @param version  trader or full
 * @param name     design name shown as the title
 * @param fileName the saved file's name
 * @param date     date printed on the sheet and used in the file name
 * @param profile  machine profile, or null when none is chosen
 * @param fabric   fabric, or null when not set
 * @param design   interpreted design
 * @param report   check results
 * @param summary  summary numbers
 * @param speeds   speeds used for the run time
 * @param threads  one entry per colour stop
 * @param traderId trader's ID; required for the trader version
 * @param footer   your name and contact, printed at the bottom of every page
 */
public record SheetInput(Version version, String name, String fileName, LocalDate date, MachineProfile profile,
                         String fabric, Design design, CheckReport report, Summary summary, RunTimeSettings speeds,
                         List<Thread> threads, String traderId, String footer) {

    /** The two versions of the sheet. */
    public enum Version { TRADER, FULL }

    /**
     * The thread of one colour stop.
     *
     * @param color   "#RRGGBB"
     * @param name    thread name
     * @param guessed true when the colour is still the app's guess
     * @param sequin  true when the stop runs on a sequin needle
     */
    public record Thread(String color, String name, boolean guessed, boolean sequin) {
    }

    public SheetInput {
        Objects.requireNonNull(version);
        Objects.requireNonNull(design);
        Objects.requireNonNull(report);
        Objects.requireNonNull(summary);
        Objects.requireNonNull(date);
        speeds = speeds == null ? RunTimeSettings.DEFAULT : speeds;
        threads = List.copyOf(threads);
        if (threads.size() != design.stops().size()) {
            throw new IllegalArgumentException("Give one thread per colour stop.");
        }
    }
}
