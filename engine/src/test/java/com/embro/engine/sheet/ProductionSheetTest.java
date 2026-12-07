package com.embro.engine.sheet;

import com.embro.engine.analysis.CheckReport;
import com.embro.engine.analysis.Checker;
import com.embro.engine.analysis.Limits;
import com.embro.engine.analysis.MachineProfile;
import com.embro.engine.analysis.RunTimeSettings;
import com.embro.engine.analysis.Summary;
import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstReader;
import com.embro.engine.dst.DstRecord;
import com.embro.engine.dst.DstWriter;
import com.embro.engine.model.Design;
import com.embro.engine.model.DesignInterpreter;
import com.embro.engine.model.InterpretOptions;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec: Production sheet PDF (both versions, trader, full, behaviour) and acceptance test T9. */
class ProductionSheetTest {

    private static final MachineProfile MACHINE = new MachineProfile("Machine A", 20, 300, 9, 1, 400, 500, 3);
    private static final LocalDate DATE = LocalDate.of(2026, 12, 7);

    private record Built(byte[] pdf, String text, int pages) {
    }

    private static SheetInput input(DstFile f, SheetInput.Version v, String traderId, MachineProfile p, Set<Integer> seq) {
        Design d = DesignInterpreter.interpret(f, new InterpretOptions(3, seq));
        CheckReport r = Checker.run(new Checker.Input(f, d, p, Limits.DEFAULT, null));
        List<SheetInput.Thread> threads = new ArrayList<>();
        for (int i = 0; i < d.stops().size(); i++) {
            threads.add(new SheetInput.Thread(i == 0 ? "#C89B3C" : "#2F6B35", i == 0 ? "Gold 1012" : "Colour " + (i + 1),
                    i != 0, seq.contains(i)));
        }
        return new SheetInput(v, "Paisley border 07", "paisley.dst", DATE, p, "Georgette", d, r,
                Summary.of(d, Limits.DEFAULT, RunTimeSettings.DEFAULT), RunTimeSettings.DEFAULT, threads, traderId,
                "Prepared by PP · +91 00000 00000");
    }

    private static Built build(SheetInput in) throws Exception {
        byte[] pdf = ProductionSheet.build(in);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getPage(0).getMediaBox().getWidth()).isEqualTo(PDRectangle.A4.getWidth());
            return new Built(pdf, new PDFTextStripper().getText(doc), doc.getNumberOfPages());
        }
    }

    private static DstFile clean() throws Exception {
        List<DstRecord> r = new ArrayList<>(List.of(DstRecord.stitch(9, 0), DstRecord.stitch(-9, 0)));
        for (int i = 0; i < 30; i++) {
            r.add(DstRecord.stitch(30, i % 2 == 0 ? 20 : -20));
        }
        r.add(DstRecord.stitch(9, 0));
        r.add(DstRecord.stitch(-9, 0));
        r.add(DstRecord.colorChange());
        for (int i = 0; i < 10; i++) {
            r.add(DstRecord.stitch(-30, 0));
        }
        return DstReader.read(DstWriter.write("clean", r));
    }

    private static DstFile sample(String name) throws Exception {
        try (InputStream in = ProductionSheetTest.class.getResourceAsStream("/samples/" + name + ".dst")) {
            return DstReader.read(in.readAllBytes());
        }
    }

    @Test
    void bothVersionsHaveHeaderPictureNumbersAndNeedleOrder() throws Exception {
        for (SheetInput.Version v : SheetInput.Version.values()) {
            Built b = build(input(clean(), v, "T-0042", MACHINE, Set.of()));
            assertThat(b.text())
                    .contains("Paisley border 07", "paisley.dst", "2026-12-07", "Machine A (20 heads, 300 mm head interval, 9 needles)")
                    .contains("Fabric: Georgette", "10 mm", "Scale 1:1 (real size)", "Key numbers", "Stitches", "Estimated run time")
                    .contains("Needle order (sewing order)", "Gold 1012", "Colour 2  (guessed)")
                    .contains("Head interval 300 mm: design width 90.9 mm fits.")
                    .contains("Prepared by PP", "Page 1 of " + b.pages());
        }
    }

    @Test
    void largeDesignsAreScaledAndSaySo() throws Exception {
        Built b = build(input(sample("dotart"), SheetInput.Version.FULL, null, MACHINE, Set.of()));
        assertThat(b.text()).contains("Scale 1:1.5 (reduced to fit the page)").doesNotContain("real size");
    }

    @Test
    void traderVersionIsShortWithTheTraderIdOnEveryPage() throws Exception {
        Built b = build(input(clean(), SheetInput.Version.TRADER, "T-0042", MACHINE, Set.of()));
        assertThat(b.pages()).isBetween(1, 2);
        assertThat(b.text()).contains("Trader version", "Trader ID: T-0042", "All checks passed.").doesNotContain("Stitch view");
        try (PDDocument doc = Loader.loadPDF(b.pdf())) {
            for (int p = 1; p <= doc.getNumberOfPages(); p++) {
                PDFTextStripper s = new PDFTextStripper();
                s.setStartPage(p);
                s.setEndPage(p);
                String page = s.getText(doc);
                assertThat(page).as("page " + p).contains("Trader ID: T-0042");
                // the faint watermark is text too
                assertThat(page.split("T-0042", -1).length - 1).as("watermark and footer on page " + p).isGreaterThanOrEqualTo(2);
            }
        }
    }

    @Test
    void traderVersionListsWarningsInPlainWords() throws Exception {
        DstFile f = DstReader.read(DstWriter.write("w", List.of(DstRecord.stitch(9, 0), DstRecord.stitch(-9, 0),
                DstRecord.stitch(30, 0), DstRecord.stitch(30, 0), DstRecord.stitch(80, 0), DstRecord.stitch(30, 0),
                DstRecord.stitch(30, 0), DstRecord.stitch(9, 0), DstRecord.stitch(-9, 0))));
        Built b = build(input(f, SheetInput.Version.TRADER, "T-7", MACHINE, Set.of()));
        assertThat(b.text()).contains("Things to watch on the machine", "Long stitch 8.0 mm", "Snags and loops.");
    }

    @Test
    void traderVersionIsRefusedForAFailingFileOrWithoutAnId() throws Exception {
        assertThatThrownBy(() -> ProductionSheet.build(input(sample("test_faults"), SheetInput.Version.TRADER, "T-1", MACHINE, Set.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("This file fails the checks, so it can't go to a trader. Fix the errors first, or export the full version for sampling.");
        assertThatThrownBy(() -> ProductionSheet.build(input(clean(), SheetInput.Version.TRADER, " ", MACHINE, Set.of())))
                .isInstanceOf(IllegalStateException.class).hasMessage("Enter the trader's ID for the trader version.");
    }

    @Test
    void fullVersionHasStitchViewCloseUpsChecksStopsAndRunTime() throws Exception {
        SheetInput in = input(sample("test_faults"), SheetInput.Version.FULL, null, MACHINE, Set.of());
        Built b = build(in);
        long located = in.report().alerts().stream().filter(a -> a.firstNumber() > 0).count();
        assertThat(b.text()).contains("Full version", "Stitch view", "Close-ups of each alert", "All checks",
                "Colour stops", "Stitch numbers", "Run time", "Sewing", "Colour changes", "Trims", "Total",
                "Untrimmed jump 23.0 mm", "Loose thread lies on the fabric.", "C3", "Design width vs head interval");
        assertThat(b.text().split("About 4× · 26 mm across", -1).length - 1).isEqualTo((int) located);
        assertThat(b.text()).contains(located + ". Warning").contains("1. Error");
        assertThat(b.text()).doesNotContain("Trader ID");
    }

    @Test
    void fullVersionWorksOnACleanFileWithoutAlertsOrProfile() throws Exception {
        Built b = build(input(clean(), SheetInput.Version.FULL, null, null, Set.of()));
        assertThat(b.text()).contains("Machine: not set", "Head interval: no machine profile chosen.", "Not run")
                .doesNotContain("Close-ups of each alert");
    }

    @Test
    void sequinStopsShowDrops() throws Exception {
        List<DstRecord> r = new ArrayList<>(List.of(DstRecord.stitch(9, 0), DstRecord.stitch(-9, 0), DstRecord.stitch(30, 0),
                DstRecord.stitch(9, 0), DstRecord.stitch(-9, 0), DstRecord.colorChange(), DstRecord.stitch(5, 0)));
        for (int i = 0; i < 4; i++) {
            r.add(DstRecord.jump(45, 0));
            r.add(DstRecord.stitch(5, 0));
        }
        Built b = build(input(DstReader.read(DstWriter.write("s", r)), SheetInput.Version.FULL, null, MACHINE, Set.of(1)));
        assertThat(b.text()).contains("Sequin", "4 drops");
    }

    @Test
    void namesTheBuiltInFontCantShowBecomeQuestionMarks() throws Exception {
        SheetInput in = input(clean(), SheetInput.Version.FULL, null, MACHINE, Set.of());
        List<SheetInput.Thread> t = new ArrayList<>(in.threads());
        t.set(0, new SheetInput.Thread("#C89B3C", "સોનેરી gold", false, false));
        SheetInput gujarati = new SheetInput(in.version(), in.name(), in.fileName(), in.date(), in.profile(), in.fabric(),
                in.design(), in.report(), in.summary(), in.speeds(), t, null, in.footer());
        assertThat(build(gujarati).text()).contains("?????? gold");
    }

    @Test
    void oneThreadPerStopIsRequired() throws Exception {
        SheetInput in = input(clean(), SheetInput.Version.FULL, null, MACHINE, Set.of());
        assertThatThrownBy(() -> new SheetInput(in.version(), in.name(), in.fileName(), in.date(), in.profile(), in.fabric(),
                in.design(), in.report(), in.summary(), null, List.of(), null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Give one thread per colour stop.");
    }

    @Test
    void fileNameFollowsTheSpec() {
        assertThat(ProductionSheet.fileName("Paisley Border 07.DST", DATE, SheetInput.Version.TRADER))
                .isEqualTo("paisley-border-07_2026-12-07_trader.pdf");
        assertThat(ProductionSheet.fileName("Kashmiri dāman (2).dst", DATE, SheetInput.Version.FULL))
                .isEqualTo("kashmiri-daman-2_2026-12-07_full.pdf");
        assertThat(ProductionSheet.fileName("", DATE, SheetInput.Version.FULL)).isEqualTo("design_2026-12-07_full.pdf");
        assertThat(ProductionSheet.fileName(null, DATE, SheetInput.Version.FULL)).isEqualTo("design_2026-12-07_full.pdf");
    }

    @Test
    void helpers() {
        assertThat(ProductionSheet.duration(42)).isEqualTo("42 s");
        assertThat(ProductionSheet.duration(125)).isEqualTo("2 min 05 s");
        assertThat(ProductionSheet.duration(3725)).isEqualTo("1 h 02 min");
        assertThat(ProductionSheet.color("nope")).isEqualTo(java.awt.Color.GRAY);
    }

    /** Spec: ready in under 5 seconds for a 100,000-stitch file; dot-art has about 50,000. */
    @Test
    void fullSheetOfALargeDesignIsFast() throws Exception {
        SheetInput in = input(sample("dotart"), SheetInput.Version.FULL, null, MACHINE, Set.of());
        ProductionSheet.build(in); // warm up
        long t = System.nanoTime();
        byte[] pdf = ProductionSheet.build(in);
        long ms = (System.nanoTime() - t) / 1_000_000;
        assertThat(ms).as("took " + ms + " ms").isLessThan(2500);
        assertThat(pdf.length).isLessThan(15_000_000);
    }
}
