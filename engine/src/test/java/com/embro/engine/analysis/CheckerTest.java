package com.embro.engine.analysis;

import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstHeader;
import com.embro.engine.dst.DstReader;
import com.embro.engine.dst.DstRecord;
import com.embro.engine.dst.DstWriter;
import com.embro.engine.model.DesignInterpreter;
import com.embro.engine.model.InterpretOptions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static com.embro.engine.analysis.Build.design;
import static com.embro.engine.analysis.Build.of;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec: Checks and alerts, checks C1 to C12, each tested below, at and above its limit. */
class CheckerTest {

    private static final MachineProfile MACHINE = new MachineProfile("A", 20, 100, 9, 1, 150, 120, 3);

    /** A clean run: tie, 20 stitches of 3 mm, tie. */
    private static Build clean() {
        return design().tie().run(20, 30).tie();
    }

    @Test
    void aCleanDesignPassesEveryCheckThatCanRun() throws Exception {
        CheckReport r = clean().check(MACHINE, null);
        assertThat(r.alerts()).isEmpty();
        assertThat(r.result()).isEqualTo(CheckReport.Result.PASS);
        assertThat(r.passedCount()).isEqualTo(12);
        assertThat(r.status(CheckId.C7).summary()).isEqualTo("Longest stitch 3.0 mm (limit 7)");
        assertThat(r.status(CheckId.C6).summary()).isEqualTo("Shortest stitch 3.00 mm (limit 0.3)");
    }

    @Test
    void machineChecksDontRunWithoutAProfile() throws Exception {
        CheckReport r = clean().check();
        for (CheckId id : List.of(CheckId.C3, CheckId.C4, CheckId.C5)) {
            assertThat(r.status(id).state()).isEqualTo(CheckStatus.State.NOT_RUN);
            assertThat(r.status(id).summary()).isEqualTo("Needs machine profile");
        }
        assertThat(r.passedCount()).isEqualTo(9);
    }

    @Nested
    class C1FileReadsCleanly {
        @Test
        void cutOffFileIsAnError() throws Exception {
            byte[] full = DstWriter.write("t", clean().records);
            DstFile f = DstReader.read(Arrays.copyOf(full, full.length - 3));
            CheckReport r = Checker.run(new Checker.Input(f, DesignInterpreter.interpret(f, InterpretOptions.DEFAULT), null, null, null));
            assertThat(of(r, CheckId.C1)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.ERROR);
                assertThat(a.title()).isEqualTo("File ends early");
            });
            assertThat(r.result()).isEqualTo(CheckReport.Result.FAIL);
        }

        @Test
        void strayBytesAndDataAfterEndAreErrors() throws Exception {
            byte[] full = DstWriter.write("t", clean().records);
            DstFile stray = DstReader.read(Arrays.copyOf(full, full.length - 1));
            assertThat(titles(run(stray), CheckId.C1)).containsExactly("File ends early", "Stray bytes at the end of the file");
            byte[] extra = Arrays.copyOf(full, full.length + 3);
            DstFile after = DstReader.read(extra);
            assertThat(titles(run(after), CheckId.C1)).containsExactly("Data after the end mark");
        }

        @Test
        void noStitchesIsAnError() throws Exception {
            CheckReport r = design().j(10, 0).check();
            assertThat(titles(r, CheckId.C1)).containsExactly("No stitches");
        }
    }

    @Nested
    class C2Header {
        @Test
        void headerWrittenByUsMatches() throws Exception {
            assertThat(clean().check().status(CheckId.C2).state()).isEqualTo(CheckStatus.State.PASSED);
        }

        @Test
        void wrongCountsAndSizeAreAWarning() throws Exception {
            byte[] data = DstWriter.write("t", clean().records);
            byte[] fake = DstHeader.build("t", 999, 7, 1, 2, 3, 4, 0, 0);
            System.arraycopy(fake, 0, data, 0, DstHeader.SIZE);
            CheckReport r = run(DstReader.read(data));
            assertThat(of(r, CheckId.C2)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.WARNING);
                assertThat(a.title()).contains("records 999 vs 25").contains("colour changes 7 vs 0").contains("size +X 1 vs 609");
            });
        }

        @Test
        void missingHeaderValuesAreReported() throws Exception {
            byte[] data = DstWriter.write("t", clean().records);
            byte[] text = "LA:t\r".getBytes(StandardCharsets.ISO_8859_1);
            Arrays.fill(data, 0, DstHeader.SIZE, (byte) ' ');
            System.arraycopy(text, 0, data, 0, text.length);
            data[text.length] = 0x1A;
            assertThat(titles(run(DstReader.read(data)), CheckId.C2).get(0)).contains("records missing vs 25");
        }

        @Test
        void recordCountWithOrWithoutTheEndMarkIsAccepted() throws Exception {
            List<DstRecord> recs = clean().records;
            byte[] data = DstWriter.write("t", recs);
            int[] right = {recs.size(), recs.size() + 1, recs.size() + 2};
            for (int st : right) {
                byte[] h = DstHeader.build("t", st, 0, 609, 0, 0, 0, 0, 0);
                System.arraycopy(h, 0, data, 0, DstHeader.SIZE);
                assertThat(of(run(DstReader.read(data)), CheckId.C2)).as("ST=" + st).isEmpty();
            }
        }
    }

    @Nested
    class C3HeadInterval {
        @Test
        void widerThanTheIntervalIsAnError() throws Exception {
            CheckReport r = design().run(10, 100).s(1, 0).check(MACHINE, null);
            assertThat(of(r, CheckId.C3)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.ERROR);
                assertThat(a.title()).isEqualTo("Width 100.1 mm is wider than the head interval 100 mm");
            });
        }

        @Test
        void exactlyTheIntervalIsAWarning() throws Exception {
            CheckReport r = design().run(10, 100).check(MACHINE, null);
            assertThat(of(r, CheckId.C3)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.WARNING);
                assertThat(a.title()).isEqualTo("Width 100.0 mm = head interval 100 mm");
            });
        }

        @Test
        void oneMillimetreGapIsFine() throws Exception {
            CheckReport r = design().run(9, 110).check(MACHINE, null);
            assertThat(of(r, CheckId.C3)).isEmpty();
            assertThat(r.status(CheckId.C3).summary()).isEqualTo("Width 99.0 mm fits head interval 100 mm");
        }
    }

    @Nested
    class C4FrameTravel {
        @Test
        void tallerThanTheFrameIsAnError() throws Exception {
            Build b = design().tie();
            for (int i = 0; i < 11; i++) {
                b.s(0, 110);
            }
            CheckReport r = b.s(0, 1).check(MACHINE, null);
            assertThat(titles(r, CheckId.C4)).containsExactly("Size 0.9 × 121.1 mm is larger than frame travel 150 × 120 mm");
        }

        @Test
        void withinTheFramePasses() throws Exception {
            assertThat(clean().check(MACHINE, null).status(CheckId.C4).state()).isEqualTo(CheckStatus.State.PASSED);
        }
    }

    @Nested
    class C5Needles {
        private Build stops(int n) {
            Build b = clean();
            for (int i = 1; i < n; i++) {
                b.color().tie().run(3, 30).tie();
            }
            return b;
        }

        @Test
        void moreKnownColoursThanNeedlesIsAnError() throws Exception {
            List<String> colours = List.of("a", "b", "c", "d", "e", "f", "g", "h", "i");
            CheckReport r = stops(9).check(MACHINE, colours);
            assertThat(of(r, CheckId.C5)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.ERROR);
                assertThat(a.title()).isEqualTo("9 thread colours but only 8 thread needles");
            });
        }

        @Test
        void repeatedColoursShareANeedle() throws Exception {
            List<String> colours = List.of("a", "b", "a", "b", "a", "b", "a", "b", "a");
            CheckReport r = stops(9).check(MACHINE, colours);
            assertThat(of(r, CheckId.C5)).isEmpty();
            assertThat(r.status(CheckId.C5).summary()).isEqualTo("2 thread colours, 8 thread needles");
        }

        @Test
        void unknownColoursGiveAWarningOnly() throws Exception {
            CheckReport r = stops(9).check(MACHINE, null);
            assertThat(of(r, CheckId.C5)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.WARNING);
                assertThat(a.title()).isEqualTo("9 colour stops but only 8 thread needles");
            });
            assertThat(of(stops(8).check(MACHINE, null), CheckId.C5)).isEmpty();
        }
    }

    @Nested
    class C6ShortStitches {
        private CheckReport withMiddle(int dx) throws Exception {
            return design().tie().run(3, 30).s(dx, 0).run(3, 30).tie().check();
        }

        @Test
        void under03IsAnError() throws Exception {
            assertThat(of(withMiddle(2), CheckId.C6)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.ERROR);
                assertThat(a.title()).isEqualTo("Short stitch 0.20 mm");
                assertThat(a.firstNumber()).isEqualTo(6);
            });
        }

        @Test
        void from03ToUnder05IsAWarning() throws Exception {
            assertThat(of(withMiddle(3), CheckId.C6)).extracting(Alert::severity).containsExactly(Severity.WARNING);
            assertThat(of(withMiddle(4), CheckId.C6)).extracting(Alert::severity).containsExactly(Severity.WARNING);
        }

        @Test
        void exactly05IsFine() throws Exception {
            assertThat(of(withMiddle(5), CheckId.C6)).isEmpty();
        }

        @Test
        void tiesDontCount() throws Exception {
            CheckReport r = design().s(2, 0).s(-2, 0).run(5, 30).s(2, 0).s(-2, 0).check();
            assertThat(of(r, CheckId.C6)).isEmpty();
        }

        @Test
        void neighbouringShortStitchesAreOneAlert() throws Exception {
            CheckReport r = design().tie().run(3, 30).run(6, 2).run(3, 30).tie().check();
            assertThat(of(r, CheckId.C6)).singleElement().satisfies(a -> {
                assertThat(a.title()).isEqualTo("Short stitches under 0.3 mm ×6");
                assertThat(a.where()).isEqualTo("#6–11 · colour 1");
                assertThat(a.count()).isEqualTo(6);
            });
        }

        @Test
        void farApartShortStitchesAreSeparateAlerts() throws Exception {
            CheckReport r = design().tie().run(3, 30).s(2, 0).run(10, 30).s(2, 0).run(3, 30).tie().check();
            assertThat(of(r, CheckId.C6)).hasSize(2);
        }
    }

    @Nested
    class C7LongStitches {
        @Test
        void over7mmIsAWarning() throws Exception {
            CheckReport r = design().tie().run(3, 30).s(71, 0).run(3, 30).tie().check();
            assertThat(titles(r, CheckId.C7)).containsExactly("Long stitch 7.1 mm");
            assertThat(of(r, CheckId.C7).get(0).severity()).isEqualTo(Severity.WARNING);
        }

        @Test
        void exactly7mmIsFine() throws Exception {
            assertThat(of(design().tie().run(3, 30).s(70, 0).run(3, 30).tie().check(), CheckId.C7)).isEmpty();
        }
    }

    @Nested
    class C8Density {
        /** A stitch to x=5 mm, then {@code n} stitches back and forth 0.3 mm: 1 + n needle hits in one spot. */
        private CheckReport hits(int n) throws Exception {
            Build b = design().tie().run(5, 10);
            for (int i = 0; i < n; i++) {
                b.s(i % 2 == 0 ? 5 : -5, 0);
            }
            return b.run(5, 30).tie().check();
        }

        @Test
        void eightHitsAreFine() throws Exception {
            assertThat(of(hits(7), CheckId.C8)).isEmpty();
        }

        @Test
        void nineHitsAreAWarning() throws Exception {
            assertThat(of(hits(8), CheckId.C8)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.WARNING);
                assertThat(a.title()).isEqualTo("Density 9 hits per 1 mm (limit 8)");
            });
        }

        @Test
        void thirteenHitsAreAnError() throws Exception {
            assertThat(of(hits(12), CheckId.C8)).extracting(Alert::severity).containsExactly(Severity.ERROR);
            assertThat(of(hits(11), CheckId.C8)).extracting(Alert::severity).containsExactly(Severity.WARNING);
        }
    }

    @Nested
    class C9UntrimmedJumps {
        private CheckReport jump(int dx) throws Exception {
            return design().tie().run(3, 30).tie().j(dx, 0).tie().run(3, 30).tie().check();
        }

        @Test
        void under2mmIsFine() throws Exception {
            assertThat(of(jump(19), CheckId.C9)).isEmpty();
        }

        @Test
        void from2To7mmIsAWarning() throws Exception {
            assertThat(of(jump(20), CheckId.C9)).extracting(Alert::severity).containsExactly(Severity.WARNING);
            assertThat(of(jump(70), CheckId.C9)).extracting(Alert::severity).containsExactly(Severity.WARNING);
        }

        @Test
        void over7mmIsAnError() throws Exception {
            assertThat(of(jump(71), CheckId.C9)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.ERROR);
                assertThat(a.title()).isEqualTo("Untrimmed jump 7.1 mm");
            });
        }

        @Test
        void twoJumpsInARowAreOneMove() throws Exception {
            CheckReport r = design().tie().run(3, 30).tie().j(100, 0).j(100, 0).tie().run(3, 30).tie().check();
            assertThat(of(r, CheckId.C9)).singleElement().satisfies(a -> {
                assertThat(a.title()).isEqualTo("Untrimmed jump 20.0 mm");
                assertThat(a.count()).isEqualTo(2);
            });
        }

        @Test
        void jumpsBeforeTheFirstStitchDontCount() throws Exception {
            assertThat(of(design().j(100, 0).j(50, 0).tie().run(3, 30).tie().check(), CheckId.C9)).isEmpty();
        }

        @Test
        void trimsAreNotJumps() throws Exception {
            assertThat(of(design().tie().run(3, 30).tie().trim(300).tie().run(3, 30).tie().check(), CheckId.C9)).isEmpty();
        }
    }

    @Nested
    class C10Ties {
        @Test
        void tiesOnBothSidesPass() throws Exception {
            CheckReport r = design().tie().run(3, 30).tie().trim(300).tie().run(3, 30).tie().check();
            assertThat(of(r, CheckId.C10)).isEmpty();
            assertThat(r.status(CheckId.C10).summary()).isEqualTo("All 1 trims have tie-in and tie-off");
        }

        @Test
        void missingTieOffIsAWarning() throws Exception {
            CheckReport r = design().tie().run(3, 30).trim(300).tie().run(3, 30).tie().check();
            assertThat(titles(r, CheckId.C10)).containsExactly("No tie-off before trim");
            assertThat(of(r, CheckId.C10).get(0).severity()).isEqualTo(Severity.WARNING);
        }

        @Test
        void missingTieInIsAWarning() throws Exception {
            CheckReport r = design().tie().run(3, 30).tie().trim(300).run(3, 30).tie().check();
            assertThat(titles(r, CheckId.C10)).containsExactly("No tie-in after trim");
        }

        @Test
        void missingBothIsOneAlert() throws Exception {
            CheckReport r = design().tie().run(3, 30).trim(300).run(3, 30).tie().check();
            assertThat(titles(r, CheckId.C10)).containsExactly("No tie-off or tie-in at trim");
        }

        @Test
        void aTrimWithNoStitchesAroundItIsIgnored() throws Exception {
            CheckReport r = design().trim(300).tie().run(3, 30).tie().check();
            assertThat(r.status(CheckId.C10).summary()).isEqualTo("All 1 trims have tie-in and tie-off");
            assertThat(design().trim(300).trim(300).tie().run(3, 30).tie().check().status(CheckId.C10).summary())
                    .isEqualTo("All 1 trims have tie-in and tie-off");
        }
    }

    @Nested
    class C11ColourStops {
        @Test
        void emptyStopIsAWarning() throws Exception {
            CheckReport r = clean().color().color().tie().run(3, 30).tie().check();
            assertThat(of(r, CheckId.C11)).singleElement().satisfies(a -> {
                assertThat(a.severity()).isEqualTo(Severity.WARNING);
                assertThat(a.title()).isEqualTo("Empty colour stop (colour 2)");
            });
        }

        @Test
        void sameColourTwiceInARowNeedsColours() throws Exception {
            Build b = clean().color().tie().run(3, 30).tie().color().tie().run(3, 30).tie();
            assertThat(of(b.check(null, null), CheckId.C11)).isEmpty();
            CheckReport r = b.check(null, List.of("gold", "gold", "red"));
            assertThat(titles(r, CheckId.C11)).containsExactly("Same colour twice in a row (colours 1 and 2)");
            assertThat(r.status(CheckId.C11).summary()).isEqualTo("No empty or repeated colour stops");
        }

        @Test
        void aSingleEmptyDesignHasNoEmptyStopAlert() throws Exception {
            assertThat(of(design().check(), CheckId.C11)).isEmpty();
        }
    }

    @Nested
    class C12WideSatin {
        @Test
        void satinOver7mmIsAWarning() throws Exception {
            CheckReport r = design().tie().satin(12, 80).tie().check();
            assertThat(titles(r, CheckId.C12)).containsExactly("Satin column 8.0 mm wide with no split");
        }

        @Test
        void satinUpTo7mmIsFine() throws Exception {
            CheckReport r = design().tie().satin(12, 60).tie().check();
            assertThat(of(r, CheckId.C12)).isEmpty();
            assertThat(r.status(CheckId.C12).summary()).isEqualTo("Widest satin 6.0 mm (limit 7)");
        }

        @Test
        void noSatinIsSaid() throws Exception {
            assertThat(clean().check().status(CheckId.C12).summary()).isEqualTo("No satin columns found");
        }
    }

    @Nested
    class Report {
        @Test
        void errorsComeFirstThenWarningsByStitchNumber() throws Exception {
            CheckReport r = design().tie().run(3, 30).s(71, 0).run(3, 30).s(2, 0).run(3, 30).tie().check();
            assertThat(r.alerts()).extracting(Alert::severity).containsExactly(Severity.ERROR, Severity.WARNING);
            assertThat(r.result()).isEqualTo(CheckReport.Result.FAIL);
            assertThat(r.errorCount()).isEqualTo(1);
            assertThat(r.warningCount()).isEqualTo(1);
        }

        @Test
        void warningsOnlyMeanReview() throws Exception {
            assertThat(design().tie().run(3, 30).s(71, 0).run(3, 30).tie().check().result()).isEqualTo(CheckReport.Result.REVIEW);
        }

        @Test
        void alertsPointAtTheProblem() throws Exception {
            Alert a = of(design().tie().run(3, 30).s(71, 0).run(3, 30).tie().check(), CheckId.C7).get(0);
            assertThat(a.xMm()).isEqualTo(16.1);
            assertThat(a.yMm()).isEqualTo(0.0);
            assertThat(a.measured()).isEqualTo(7.1);
            assertThat(a.limit()).isEqualTo(7.0);
            assertThat(a.why()).isEqualTo("Snags and loops.");
        }

        @Test
        void limitsDefaultWhenNotGiven() throws Exception {
            DstFile f = clean().file();
            Checker.Input in = new Checker.Input(f, DesignInterpreter.interpret(f, InterpretOptions.DEFAULT), null, null, null);
            assertThat(in.limits()).isEqualTo(Limits.DEFAULT);
        }

        @Test
        void machineProfileRejectsNonsense() {
            assertThatThrownBy(() -> new MachineProfile("x", 1, 100, 0, 0, 100, 100, 3)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new MachineProfile("x", 1, 100, 6, 7, 100, 100, 3)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new MachineProfile("x", 1, 0, 6, 1, 100, 100, 3)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> new MachineProfile("x", 1, 100, 6, 1, 100, 100, 0)).isInstanceOf(IllegalArgumentException.class);
            assertThat(MACHINE.threadNeedles()).isEqualTo(8);
        }
    }

    private static CheckReport run(DstFile f) {
        return Checker.run(new Checker.Input(f, DesignInterpreter.interpret(f, InterpretOptions.DEFAULT), null, null, null));
    }

    private static List<String> titles(CheckReport r, CheckId id) {
        return of(r, id).stream().map(Alert::title).toList();
    }
}
