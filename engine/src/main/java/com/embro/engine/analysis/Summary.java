package com.embro.engine.analysis;

import com.embro.engine.model.ColorStop;
import com.embro.engine.model.Design;
import com.embro.engine.model.EventType;
import com.embro.engine.model.StitchEvent;

/**
 * The numbers in the inspector's summary panel (spec: Left: summary).
 *
 * @param widthMm          design width
 * @param heightMm         design height
 * @param stitches         needle-down stitches
 * @param colors           colour stops that sew something
 * @param colorChanges     colour change commands
 * @param trims            trims
 * @param jumps            untrimmed jumps
 * @param sequins          sequin drops
 * @param averageStitchMm  average stitch length
 * @param longestStitchMm  longest stitch
 * @param satinShare       share of satin stitches, 0 to 1 (detected)
 * @param fillShare        share of fill stitches, 0 to 1 (detected)
 * @param runShare         share of running stitches, 0 to 1 (detected; ties count as running)
 * @param sewingSeconds    stitches at the sewing speed
 * @param sequinSeconds    sequin drops at the sequin speed
 * @param colorStopSeconds colour changes
 * @param trimSeconds      trims
 * @param startOffsetMm    distance from the start point to the centre of the design (edge case: design starts far from the centre)
 */
public record Summary(double widthMm, double heightMm, int stitches, int colors, int colorChanges, int trims,
                      int jumps, int sequins, double averageStitchMm, double longestStitchMm,
                      double satinShare, double fillShare, double runShare,
                      double sewingSeconds, double sequinSeconds, double colorStopSeconds, double trimSeconds,
                      double startOffsetMm) {

    /** Estimated run time in seconds: sewing + sequins + colour stops + trims. */
    public double runTimeSeconds() {
        return sewingSeconds + sequinSeconds + colorStopSeconds + trimSeconds;
    }

    /** Builds the summary of {@code design}. */
    public static Summary of(Design design, Limits limits, RunTimeSettings speeds) {
        RunTimeSettings s = speeds == null ? RunTimeSettings.DEFAULT : speeds;
        StitchClassifier.Result types = Checker.classify(design, limits);
        int[] b = design.bounds();
        double total = 0;
        double longest = 0;
        int count = 0;
        for (StitchEvent e : design.events()) {
            if (e.type() == EventType.STITCH) {
                total += e.length();
                longest = Math.max(longest, e.length());
                count++;
            }
        }
        int colors = (int) design.stops().stream().filter(c -> !c.isEmpty()).count();
        double cx = (b[0] + b[2]) / 2.0;
        double cy = (b[1] + b[3]) / 2.0;
        return new Summary(
                (b[2] - b[0]) / 10.0, (b[3] - b[1]) / 10.0,
                design.stitchCount(), colors, design.colorChangeCount(), design.trimCount(),
                design.jumpCount(), design.sequinCount(),
                count == 0 ? 0 : total / count / 10.0, longest / 10.0,
                types.share(StitchType.SATIN), types.share(StitchType.FILL), types.share(StitchType.RUN),
                design.stitchCount() * 60.0 / s.stitchesPerMinute(),
                design.sequinCount() * 60.0 / s.sequinsPerMinute(),
                design.colorChangeCount() * s.colorChangeSeconds(),
                design.trimCount() * s.trimSeconds(),
                count == 0 ? 0 : Math.hypot(cx, cy) / 10.0);
    }

    /** Stitches per colour stop, for the colour sequence list. */
    public static int[] stitchesPerStop(Design design) {
        return design.stops().stream().mapToInt(ColorStop::stitches).toArray();
    }
}
