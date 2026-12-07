package com.embro.engine.sheet;

import com.embro.engine.analysis.Alert;
import com.embro.engine.analysis.CheckReport;
import com.embro.engine.analysis.CheckStatus;
import com.embro.engine.analysis.Severity;
import com.embro.engine.analysis.Summary;
import com.embro.engine.model.ColorStop;
import com.embro.engine.model.Design;
import com.embro.engine.model.StitchEvent;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the production sheet PDF (spec: Production sheet PDF). A4 portrait, white background.
 * <p>
 * Both versions: header, design picture with a 10 mm scale bar (1:1 when it fits the page width),
 * key numbers, needle table in sewing order, head-interval fit, result badge, footer with page n of N.
 * Trader version adds warnings in plain words and the trader's ID on every page; it is refused for a
 * file that fails the checks. Full version adds a stitch-view page, a close-up per alert, the full
 * checks table, colour stops with stitch ranges and the run-time breakdown.
 */
public final class ProductionSheet {

    static final float MM = 72f / 25.4f;
    static final float PAGE_W = PDRectangle.A4.getWidth();
    static final float PAGE_H = PDRectangle.A4.getHeight();
    static final float MARGIN = 15 * MM;
    static final float CONTENT_W = PAGE_W - 2 * MARGIN;
    static final float FOOTER_H = 12 * MM;
    /** Space for the design picture on page 1, mm. */
    static final float PICTURE_W_MM = (PAGE_W - 2 * MARGIN) / MM;
    static final float PICTURE_H_MM = 110;
    /** Thread width in the realistic picture, mm. */
    static final float THREAD_MM = 0.4f;
    /** Close-ups show this much of the design across, mm: about 4x in a 105 mm box (spec). */
    static final float CLOSEUP_SPAN_MM = 26;

    private static final Color TEXT = new Color(0x1E, 0x22, 0x28);
    private static final Color MUTED = new Color(0x5E, 0x65, 0x70);
    private static final Color RULE = new Color(0xDA, 0xDD, 0xE2);
    private static final Color JUMP = new Color(0x9A, 0xA0, 0xA6);
    private static final Color ERR = new Color(0xB4, 0x23, 0x18);
    private static final Color WARN = new Color(0x8A, 0x5D, 0x06);
    private static final Color OK = new Color(0x2E, 0x7D, 0x4F);

    private final SheetInput in;
    private final PDDocument doc = new PDDocument();
    private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private PDPageContentStream cs;
    private float y;

    private ProductionSheet(SheetInput in) {
        this.in = in;
    }

    /**
     * Builds the PDF.
     *
     * @throws IllegalStateException for a trader sheet of a file that fails the checks, or without a trader ID
     */
    public static byte[] build(SheetInput in) {
        if (in.version() == SheetInput.Version.TRADER) {
            if (in.report().result() == CheckReport.Result.FAIL) {
                throw new IllegalStateException("This file fails the checks, so it can't go to a trader. "
                        + "Fix the errors first, or export the full version for sampling.");
            }
            if (in.traderId() == null || in.traderId().isBlank()) {
                throw new IllegalStateException("Enter the trader's ID for the trader version.");
            }
        }
        try {
            return new ProductionSheet(in).render();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** "paisley-border-07_2026-12-07_trader.pdf" (spec: file name). */
    public static String fileName(String designName, java.time.LocalDate date, SheetInput.Version version) {
        String base = designName == null ? "" : designName.replaceAll("(?i)\\.dst$", "");
        String slug = Normalizer.normalize(base, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (slug.isEmpty()) {
            slug = "design";
        }
        return slug + "_" + date + "_" + version.name().toLowerCase(Locale.ROOT) + ".pdf";
    }

    private byte[] render() throws IOException {
        firstPage();
        if (in.version() == SheetInput.Version.TRADER) {
            traderWarnings();
        } else {
            stitchViewPage();
            closeUps();
            checksTable();
            colourStops();
            runTime();
        }
        closeStream();
        decorate();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        doc.close();
        return out.toByteArray();
    }

    // ---- page 1: both versions -------------------------------------------------------------

    private void firstPage() throws IOException {
        newPage();
        Summary s = in.summary();
        text(bold, 16, MARGIN, y - 16, TEXT, nameOr(in.name()));
        badge(in.report().result());
        y -= 22;
        text(regular, 10, MARGIN, y - 10, MUTED, in.fileName() + "  ·  " + in.date().format(DateTimeFormatter.ISO_LOCAL_DATE)
                + "  ·  " + (in.version() == SheetInput.Version.TRADER ? "Trader version" : "Full version"));
        y -= 14;
        text(regular, 10, MARGIN, y - 10, MUTED, "Machine: " + (in.profile() == null ? "not set" : in.profile().name()
                + " (" + in.profile().heads() + " heads, " + num(in.profile().headIntervalMm()) + " mm head interval, "
                + in.profile().needles() + " needles)") + "  ·  Fabric: " + (in.fabric() == null ? "not set" : in.fabric()));
        y -= 20;

        // picture
        int[] b = in.design().bounds();
        float wMm = Math.max((b[2] - b[0]) / 10f, 1);
        float hMm = Math.max((b[3] - b[1]) / 10f, 1);
        float scale = Math.min(1f, Math.min(PICTURE_W_MM / wMm, PICTURE_H_MM / hMm));
        float boxW = wMm * scale * MM;
        float boxH = hMm * scale * MM;
        float px = MARGIN + (CONTENT_W - boxW) / 2;
        float py = y - boxH;
        drawDesign(b[0], b[1], wMm * 10, hMm * 10, px, py, boxW, boxH, true, null);
        y = py - 8;
        // scale bar: 10 mm at the picture's scale
        float bar = 10 * MM * scale;
        cs.setStrokingColor(TEXT);
        cs.setLineWidth(1);
        cs.moveTo(MARGIN, y);
        cs.lineTo(MARGIN + bar, y);
        cs.moveTo(MARGIN, y - 3);
        cs.lineTo(MARGIN, y + 3);
        cs.moveTo(MARGIN + bar, y - 3);
        cs.lineTo(MARGIN + bar, y + 3);
        cs.stroke();
        text(regular, 9, MARGIN + bar + 6, y - 3, MUTED, "10 mm   ·   " + (scale >= 0.999f
                ? "Scale 1:1 (real size)" : String.format(Locale.ROOT, "Scale 1:%.1f (reduced to fit the page)", 1 / scale)));
        y -= 22;

        // key numbers
        heading("Key numbers");
        String[][] key = {
                {"Size", String.format(Locale.ROOT, "%.1f × %.1f mm", s.widthMm(), s.heightMm())},
                {"Stitches", fmt(s.stitches())},
                {"Colours", String.valueOf(s.colors())},
                {"Trims", fmt(s.trims())},
                {"Sequin drops", fmt(s.sequins())},
                {"Estimated run time", duration(s.runTimeSeconds())},
        };
        float colW = CONTENT_W / 3;
        for (int i = 0; i < key.length; i++) {
            float cx = MARGIN + (i % 3) * colW;
            float cy = y - (i / 3) * 30;
            text(regular, 9, cx, cy - 9, MUTED, key[i][0]);
            text(bold, 12, cx, cy - 23, TEXT, key[i][1]);
        }
        y -= 66;
        String fit;
        if (in.profile() == null) {
            fit = "Head interval: no machine profile chosen.";
        } else {
            double interval = in.profile().headIntervalMm();
            fit = s.widthMm() > interval
                    ? String.format(Locale.ROOT, "Head interval %s mm: design width %.1f mm does NOT fit.", num(interval), s.widthMm())
                    : String.format(Locale.ROOT, "Head interval %s mm: design width %.1f mm fits.", num(interval), s.widthMm());
        }
        text(regular, 10, MARGIN, y - 10, TEXT, fit);
        y -= 22;

        needleTable();
    }

    private void needleTable() throws IOException {
        heading("Needle order (sewing order)");
        float[] cols = {MARGIN, MARGIN + 14 * MM, MARGIN + 110 * MM, MARGIN + 140 * MM};
        tableHeader(cols, "Step", "Thread", "Needle", "Stitches");
        Design d = in.design();
        for (ColorStop stop : d.stops()) {
            ensure(18);
            SheetInput.Thread t = in.threads().get(stop.index());
            text(regular, 10, cols[0], y - 12, TEXT, String.valueOf(stop.index() + 1));
            swatch(cols[1], y - 13, t);
            text(regular, 10, cols[1] + 16, y - 12, TEXT, t.name() + (t.guessed() ? "  (guessed)" : ""));
            text(regular, 10, cols[2], y - 12, TEXT, t.sequin() ? "Sequin" : "Thread");
            text(regular, 10, cols[3], y - 12, TEXT, stop.isEmpty() ? "empty"
                    : t.sequin() ? fmt(stop.sequinDrops()) + " drops" : fmt(stop.stitches()));
            y -= 18;
            rule();
        }
        y -= 10;
    }

    // ---- trader version --------------------------------------------------------------------

    private void traderWarnings() throws IOException {
        List<Alert> warnings = in.report().alerts();
        if (warnings.isEmpty()) {
            ensure(30);
            text(regular, 10, MARGIN, y - 12, OK, "All checks passed.");
            y -= 24;
            return;
        }
        heading("Things to watch on the machine");
        for (Alert a : warnings) {
            List<String> lines = wrap(regular, 10, a.title() + " — " + a.why(), CONTENT_W - 10);
            ensure(14 * lines.size() + 6);
            text(bold, 10, MARGIN, y - 11, WARN, "•");
            for (String l : lines) {
                text(regular, 10, MARGIN + 10, y - 11, TEXT, l);
                y -= 14;
            }
            y -= 4;
        }
    }

    // ---- full version ----------------------------------------------------------------------

    private void stitchViewPage() throws IOException {
        newPage();
        text(bold, 13, MARGIN, y - 13, TEXT, "Stitch view");
        y -= 18;
        text(regular, 9, MARGIN, y - 9, MUTED, "Thin lines = stitches, dashed grey = jumps and trims, numbered rings = alerts (see close-ups).");
        y -= 16;
        int[] b = in.design().bounds();
        float wMm = Math.max((b[2] - b[0]) / 10f, 1);
        float hMm = Math.max((b[3] - b[1]) / 10f, 1);
        float availH = y - MARGIN - FOOTER_H;
        float scale = Math.min(CONTENT_W / (wMm * MM), availH / (hMm * MM));
        float boxW = wMm * MM * scale;
        float boxH = hMm * MM * scale;
        float px = MARGIN + (CONTENT_W - boxW) / 2;
        float py = y - boxH;
        drawDesign(b[0], b[1], wMm * 10, hMm * 10, px, py, boxW, boxH, false, null);
        int n = 0;
        for (Alert a : located()) {
            n++;
            float ax = px + (float) ((a.xMm() * 10 - b[0]) / (wMm * 10) * boxW);
            float ay = py + boxH - (float) ((a.yMm() * 10 - b[1]) / (hMm * 10) * boxH);
            ring(ax, ay, 6, a.severity());
            text(bold, 7, ax + 7, ay + 4, a.severity() == Severity.ERROR ? ERR : WARN, String.valueOf(n));
        }
        y = py - 10;
    }

    private void closeUps() throws IOException {
        List<Alert> list = located();
        if (list.isEmpty()) {
            return;
        }
        newPage();
        text(bold, 13, MARGIN, y - 13, TEXT, "Close-ups of each alert");
        y -= 24;
        float boxW = 105 * MM;
        float boxH = 70 * MM;
        float spanX = CLOSEUP_SPAN_MM * 10;
        float spanY = spanX * boxH / boxW;
        int n = 0;
        for (Alert a : list) {
            n++;
            if (y - boxH < MARGIN + FOOTER_H) {
                newPage();
            }
            float px = MARGIN;
            float py = y - boxH;
            float rx = (float) (a.xMm() * 10 - spanX / 2);
            float ry = (float) (a.yMm() * 10 - spanY / 2);
            cs.setStrokingColor(RULE);
            cs.setLineWidth(0.5f);
            cs.addRect(px, py, boxW, boxH);
            cs.stroke();
            drawDesign(rx, ry, spanX, spanY, px, py, boxW, boxH, false, new int[]{a.firstNumber(), a.lastNumber()});
            float cx = px + boxW / 2;
            float cy = py + boxH / 2;
            ring(cx, cy, 10, a.severity());
            // text beside
            float tx = px + boxW + 8;
            float tw = CONTENT_W - boxW - 8;
            float ty = y;
            text(bold, 11, tx, ty - 12, a.severity() == Severity.ERROR ? ERR : WARN, n + ". " + (a.severity() == Severity.ERROR ? "Error" : "Warning"));
            ty -= 18;
            for (String l : wrap(bold, 10, a.title(), tw)) {
                text(bold, 10, tx, ty - 10, TEXT, l);
                ty -= 13;
            }
            for (String l : wrap(regular, 9, a.where(), tw)) {
                text(regular, 9, tx, ty - 10, MUTED, l);
                ty -= 12;
            }
            for (String l : wrap(regular, 9, a.why(), tw)) {
                text(regular, 9, tx, ty - 10, TEXT, l);
                ty -= 12;
            }
            text(regular, 8, tx, ty - 12, MUTED, String.format(Locale.ROOT, "About %.0f× · %.0f mm across", boxW / (spanX / 10 * MM), CLOSEUP_SPAN_MM));
            y = py - 14;
        }
    }

    private void checksTable() throws IOException {
        newPage();
        text(bold, 13, MARGIN, y - 13, TEXT, "All checks");
        y -= 24;
        float[] cols = {MARGIN, MARGIN + 14 * MM, MARGIN + 70 * MM, MARGIN + 92 * MM};
        tableHeader(cols, "Check", "What", "Result", "Measured");
        for (CheckStatus s : in.report().statuses()) {
            String result = switch (s.state()) {
                case PASSED -> "Passed";
                case ALERTS -> worst(s.check()) == Severity.ERROR ? "Error" : "Warning";
                case NOT_RUN -> "Not run";
            };
            Color c = switch (result) {
                case "Passed" -> OK;
                case "Error" -> ERR;
                case "Warning" -> WARN;
                default -> MUTED;
            };
            List<String> what = wrap(regular, 9, s.summary(), PAGE_W - MARGIN - cols[3]);
            ensure(14 * Math.max(1, what.size()) + 6);
            text(regular, 10, cols[0], y - 12, TEXT, s.check().name());
            text(regular, 10, cols[1], y - 12, TEXT, s.check().title());
            text(bold, 10, cols[2], y - 12, c, result);
            float yy = y;
            for (String l : what) {
                text(regular, 9, cols[3], yy - 12, MUTED, l);
                yy -= 13;
            }
            y = Math.min(y - 18, yy - 5);
            rule();
        }
        y -= 12;
        if (!in.report().alerts().isEmpty()) {
            heading("Alerts");
            for (Alert a : in.report().alerts()) {
                String line = (a.severity() == Severity.ERROR ? "Error: " : "Warning: ") + a.title()
                        + (a.where().isEmpty() ? "" : "  (" + a.where() + ")");
                List<String> lines = wrap(regular, 9, line, CONTENT_W);
                ensure(12 * lines.size() + 4);
                for (String l : lines) {
                    text(regular, 9, MARGIN, y - 10, a.severity() == Severity.ERROR ? ERR : WARN, l);
                    y -= 12;
                }
                y -= 2;
            }
        }
    }

    private void colourStops() throws IOException {
        ensure(80);
        y -= 6;
        heading("Colour stops");
        float[] cols = {MARGIN, MARGIN + 14 * MM, MARGIN + 95 * MM, MARGIN + 135 * MM, MARGIN + 160 * MM};
        tableHeader(cols, "Stop", "Thread", "Stitch numbers", "Stitches", "Trims");
        List<StitchEvent> ev = in.design().events();
        for (ColorStop s : in.design().stops()) {
            ensure(18);
            SheetInput.Thread t = in.threads().get(s.index());
            String range = s.firstEvent() >= s.endEvent() || ev.isEmpty() ? "—"
                    : "#" + fmt(ev.get(s.firstEvent()).number()) + " – " + fmt(ev.get(s.endEvent() - 1).number());
            text(regular, 10, cols[0], y - 12, TEXT, String.valueOf(s.index() + 1));
            swatch(cols[1], y - 13, t);
            text(regular, 10, cols[1] + 16, y - 12, TEXT, t.name() + (t.guessed() ? "  (guessed)" : ""));
            text(regular, 10, cols[2], y - 12, TEXT, range);
            text(regular, 10, cols[3], y - 12, TEXT, t.sequin() ? fmt(s.sequinDrops()) + " drops" : fmt(s.stitches()));
            text(regular, 10, cols[4], y - 12, TEXT, fmt(s.trims()));
            y -= 18;
            rule();
        }
        y -= 10;
    }

    private void runTime() throws IOException {
        ensure(130);
        heading("Run time");
        Summary s = in.summary();
        var sp = in.speeds();
        String[][] rows = {
                {"Sewing", fmt(s.stitches()) + " stitches at " + sp.stitchesPerMinute() + " a minute", duration(s.sewingSeconds())},
                {"Sequins", fmt(s.sequins()) + " drops at " + sp.sequinsPerMinute() + " a minute", duration(s.sequinSeconds())},
                {"Colour changes", s.colorChanges() + " stops at " + num(sp.colorChangeSeconds()) + " s each", duration(s.colorStopSeconds())},
                {"Trims", fmt(s.trims()) + " trims at " + num(sp.trimSeconds()) + " s each", duration(s.trimSeconds())},
        };
        for (String[] r : rows) {
            text(regular, 10, MARGIN, y - 12, TEXT, r[0]);
            text(regular, 10, MARGIN + 40 * MM, y - 12, MUTED, r[1]);
            text(regular, 10, MARGIN + 150 * MM, y - 12, TEXT, r[2]);
            y -= 16;
        }
        rule();
        text(bold, 10, MARGIN, y - 12, TEXT, "Total");
        text(bold, 10, MARGIN + 150 * MM, y - 12, TEXT, duration(s.runTimeSeconds()));
        y -= 20;
        text(regular, 8, MARGIN, y - 10, MUTED, "Machine speeds are assumptions until the trader's real speeds are known; change them in the machine profile.");
        y -= 14;
    }

    // ---- drawing helpers --------------------------------------------------------------------

    /**
     * Draws the part of the design inside the region {@code (rx, ry, rw, rh)} (0.1 mm, y down) into the box
     * {@code (px, py, pw, ph)} (points, y up), clipped to the box.
     */
    private void drawDesign(float rx, float ry, float rw, float rh, float px, float py, float pw, float ph,
                            boolean realistic, int[] markNumbers) throws IOException {
        float sx = pw / rw;
        float sy = ph / rh;
        cs.saveGraphicsState();
        cs.addRect(px, py, pw, ph);
        cs.clip();
        cs.setLineCapStyle(1);
        cs.setLineJoinStyle(1);
        List<StitchEvent> ev = in.design().events();
        float width = realistic ? Math.max(0.3f, THREAD_MM * 10 * sx) : 0.35f;
        int stop = -1;
        boolean open = false;
        for (StitchEvent e : ev) {
            float ax = px + (e.fromX() - rx) * sx;
            float ay = py + ph - (e.fromY() - ry) * sy;
            float bx = px + (e.x() - rx) * sx;
            float by = py + ph - (e.y() - ry) * sy;
            switch (e.type()) {
                case STITCH -> {
                    if (!open || e.colorStop() != stop) {
                        if (open) {
                            cs.stroke();
                        }
                        stop = e.colorStop();
                        cs.setStrokingColor(color(in.threads().get(stop).color()));
                        cs.setLineWidth(width);
                        cs.moveTo(ax, ay);
                        open = true;
                    }
                    cs.lineTo(bx, by);
                }
                case JUMP, TRIM -> {
                    if (open) {
                        cs.stroke();
                        open = false;
                    }
                    if (!realistic) {
                        cs.setStrokingColor(JUMP);
                        cs.setLineWidth(0.3f);
                        cs.setLineDashPattern(new float[]{2, 2}, 0);
                        cs.moveTo(ax, ay);
                        cs.lineTo(bx, by);
                        cs.stroke();
                        cs.setLineDashPattern(new float[]{}, 0);
                    }
                }
                case SEQUIN_A, SEQUIN_B -> {
                    if (open) {
                        cs.stroke();
                        open = false;
                    }
                    cs.setStrokingColor(color(in.threads().get(e.colorStop()).color()));
                    cs.setLineWidth(0.5f);
                    circle(bx, by, Math.max(1.5f, 15 * sx));
                    cs.stroke();
                }
                default -> {
                    if (open) {
                        cs.stroke();
                        open = false;
                    }
                }
            }
        }
        if (open) {
            cs.stroke();
        }
        if (markNumbers != null) {
            for (StitchEvent e : ev) {
                if (e.number() == markNumbers[0] || (e.number() == markNumbers[1] && markNumbers[1] != markNumbers[0])) {
                    float bx = px + (e.x() - rx) * sx;
                    float by = py + ph - (e.y() - ry) * sy;
                    cs.setNonStrokingColor(TEXT);
                    circle(bx, by, 1.5f);
                    cs.fill();
                    boolean last = e.number() == markNumbers[1] && markNumbers[1] != markNumbers[0];
                    text(bold, 8, bx + 4, last ? by - 10 : by + 4, TEXT, "#" + fmt(e.number()));
                }
            }
        }
        cs.restoreGraphicsState();
    }

    private void ring(float x, float y0, float r, Severity s) throws IOException {
        cs.setStrokingColor(s == Severity.ERROR ? ERR : WARN);
        cs.setLineWidth(1.2f);
        circle(x, y0, r);
        cs.stroke();
    }

    private void circle(float x, float y0, float r) throws IOException {
        float k = 0.5523f * r;
        cs.moveTo(x + r, y0);
        cs.curveTo(x + r, y0 + k, x + k, y0 + r, x, y0 + r);
        cs.curveTo(x - k, y0 + r, x - r, y0 + k, x - r, y0);
        cs.curveTo(x - r, y0 - k, x - k, y0 - r, x, y0 - r);
        cs.curveTo(x + k, y0 - r, x + r, y0 - k, x + r, y0);
        cs.closePath();
    }

    private void swatch(float x, float y0, SheetInput.Thread t) throws IOException {
        cs.setNonStrokingColor(color(t.color()));
        if (t.sequin()) {
            circle(x + 5, y0 + 5, 5);
        } else {
            cs.addRect(x, y0, 10, 10);
        }
        cs.fill();
    }

    private void badge(CheckReport.Result r) throws IOException {
        String label = switch (r) {
            case PASS -> "PASS";
            case REVIEW -> "REVIEW";
            case FAIL -> "FAIL";
        };
        Color c = switch (r) {
            case PASS -> OK;
            case REVIEW -> WARN;
            case FAIL -> ERR;
        };
        float w = bold.getStringWidth(label) / 1000 * 11 + 16;
        float x = PAGE_W - MARGIN - w;
        cs.setNonStrokingColor(c);
        cs.addRect(x, y - 20, w, 20);
        cs.fill();
        text(bold, 11, x + 8, y - 14, Color.WHITE, label);
    }

    private void heading(String title) throws IOException {
        ensure(40);
        text(bold, 11, MARGIN, y - 11, TEXT, title);
        y -= 18;
    }

    private void tableHeader(float[] cols, String... names) throws IOException {
        ensure(40);
        for (int i = 0; i < names.length; i++) {
            text(bold, 9, cols[i], y - 10, MUTED, names[i]);
        }
        y -= 14;
        rule();
    }

    private void rule() throws IOException {
        cs.setStrokingColor(RULE);
        cs.setLineWidth(0.5f);
        cs.moveTo(MARGIN, y);
        cs.lineTo(PAGE_W - MARGIN, y);
        cs.stroke();
    }

    private void text(PDFont font, float size, float x, float yy, Color c, String s) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.setNonStrokingColor(c);
        cs.newLineAtOffset(x, yy);
        cs.showText(safe(font, s));
        cs.endText();
    }

    /** Characters the built-in PDF font can't show (for example Gujarati names) become "?". */
    static String safe(PDFont font, String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                sb.append(ch);
            } catch (IOException | IllegalArgumentException e) {
                sb.append('?');
            }
        });
        return sb.toString();
    }

    private List<String> wrap(PDFont font, float size, String s, float width) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : safe(font, s).split(" ")) {
            String next = cur.isEmpty() ? word : cur + " " + word;
            if (font.getStringWidth(next) / 1000 * size > width && !cur.isEmpty()) {
                lines.add(cur.toString());
                cur = new StringBuilder(word);
            } else {
                cur = new StringBuilder(next);
            }
        }
        if (!cur.isEmpty()) {
            lines.add(cur.toString());
        }
        return lines;
    }

    // ---- pages -----------------------------------------------------------------------------

    private void newPage() throws IOException {
        closeStream();
        PDPage page = new PDPage(PDRectangle.A4);
        doc.addPage(page);
        cs = new PDPageContentStream(doc, page);
        y = PAGE_H - MARGIN;
    }

    private void ensure(float needed) throws IOException {
        if (y - needed < MARGIN + FOOTER_H) {
            newPage();
        }
    }

    private void closeStream() throws IOException {
        if (cs != null) {
            cs.close();
            cs = null;
        }
    }

    /** Footer with page n of N, and the trader ID across every page of the trader version. */
    private void decorate() throws IOException {
        int total = doc.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            PDPage page = doc.getPage(i);
            try (PDPageContentStream c = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                cs = c;
                String left = in.footer() == null ? "" : in.footer();
                if (in.version() == SheetInput.Version.TRADER) {
                    left = left + (left.isEmpty() ? "" : "  ·  ") + "Trader ID: " + in.traderId();
                    PDExtendedGraphicsState faint = new PDExtendedGraphicsState();
                    faint.setNonStrokingAlphaConstant(0.07f);
                    c.saveGraphicsState();
                    c.setGraphicsStateParameters(faint);
                    c.beginText();
                    c.setFont(bold, 54);
                    c.setNonStrokingColor(TEXT);
                    c.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(35), 120, 220));
                    c.showText(safe(bold, in.traderId()));
                    c.endText();
                    c.restoreGraphicsState();
                }
                c.setStrokingColor(RULE);
                c.setLineWidth(0.5f);
                c.moveTo(MARGIN, MARGIN + 8);
                c.lineTo(PAGE_W - MARGIN, MARGIN + 8);
                c.stroke();
                text(regular, 8, MARGIN, MARGIN - 2, MUTED, left);
                String right = "Page " + (i + 1) + " of " + total;
                float w = regular.getStringWidth(right) / 1000 * 8;
                text(regular, 8, PAGE_W - MARGIN - w, MARGIN - 2, MUTED, right);
            }
        }
        cs = null;
    }

    // ---- small helpers ---------------------------------------------------------------------

    private List<Alert> located() {
        return in.report().alerts().stream().filter(a -> a.firstNumber() > 0).toList();
    }

    private Severity worst(com.embro.engine.analysis.CheckId id) {
        return in.report().alerts().stream().filter(a -> a.check() == id)
                .anyMatch(a -> a.severity() == Severity.ERROR) ? Severity.ERROR : Severity.WARNING;
    }

    static Color color(String hex) {
        try {
            return new Color(Integer.parseInt(hex.substring(1), 16));
        } catch (RuntimeException e) {
            return Color.GRAY;
        }
    }

    static String duration(double seconds) {
        long s = Math.max(0, Math.round(seconds));
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) {
            return h + " h " + String.format(Locale.ROOT, "%02d", m) + " min";
        }
        if (m > 0) {
            return m + " min " + String.format(Locale.ROOT, "%02d", sec) + " s";
        }
        return sec + " s";
    }

    private static String fmt(int n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static String nameOr(String s) {
        return s == null || s.isBlank() ? "Design" : s;
    }

}
