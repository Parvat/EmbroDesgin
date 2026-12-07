package com.embro.server.files;

import com.embro.engine.analysis.CheckReport;
import com.embro.engine.analysis.Checker;
import com.embro.engine.analysis.Limits;
import com.embro.engine.analysis.MachineProfile;
import com.embro.engine.analysis.RunTimeSettings;
import com.embro.engine.analysis.StitchClassifier;
import com.embro.engine.analysis.Summary;
import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstFormatException;
import com.embro.engine.dst.DstReader;
import com.embro.engine.model.ColorStop;
import com.embro.engine.model.Design;
import com.embro.engine.model.DesignInterpreter;
import com.embro.engine.model.InterpretOptions;
import com.embro.engine.model.StitchEvent;
import com.embro.engine.sheet.ProductionSheet;
import com.embro.engine.sheet.SheetInput;
import com.embro.server.AppProperties;
import com.embro.server.profiles.ProfileStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** Upload, open, re-check and colour files (spec: User flow; Tech: server endpoints). */
@Service
public class FileService {

    private final FileStore files;
    private final ProfileStore profiles;
    private final Path storage;
    private final String sheetFooter;

    public FileService(FileStore files, ProfileStore profiles, AppProperties props) throws IOException {
        this.files = files;
        this.profiles = profiles;
        this.storage = Path.of(props.storageDir());
        this.sheetFooter = props.sheetFooter();
        Files.createDirectories(storage);
    }

    /** Result of analysing a file with its current settings. */
    private record Analysis(DstFile file, Design design, CheckReport report, Summary summary,
                            StitchClassifier.Result types, MachineProfile profile) {
    }

    /** Reads, checks and saves an uploaded DST. Refuses files that aren't DST, saving nothing. */
    @Transactional
    public FileView upload(byte[] data, String originalName, Long profileId, String fabric) throws DstFormatException {
        DstFile dst = DstReader.read(data);
        if (profileId != null) {
            profiles.get(profileId);
        }
        UUID id = UUID.randomUUID();
        Path path = storage.resolve(id + ".dst");
        write(path, data);
        String clean = cleanName(originalName);
        FileRecord rec = new FileRecord(id, uniqueName(clean), clean, path.toString(), data.length, Instant.now(),
                profileId, fabric, null, List.of(), "PASS", 0, 0, 0, 0, 0);
        Analysis a = analyse(dst, rec);
        rec = withResult(rec, a);
        try {
            files.insert(rec);
        } catch (RuntimeException e) {
            delete(path);
            throw e;
        }
        return view(rec, a);
    }

    public List<FileRecord.ListItem> list() {
        return files.list();
    }

    public FileView open(UUID id) throws DstFormatException {
        FileRecord rec = files.get(id);
        return view(rec, analyse(read(rec), rec));
    }

    /** Changes machine profile or fabric and re-runs the checks (spec: changing either re-runs the checks). */
    @Transactional
    public FileView recheck(UUID id, Long profileId, String fabric) throws DstFormatException {
        if (profileId != null) {
            profiles.get(profileId);
        }
        FileRecord old = files.get(id);
        FileRecord rec = new FileRecord(old.id(), old.name(), old.originalName(), old.storedPath(), old.sizeBytes(),
                old.uploadedAt(), profileId, fabric, old.stopColors(), old.sequinStops(), old.result(), old.stitches(),
                old.widthMm(), old.heightMm(), old.errors(), old.warnings());
        Analysis a = analyse(read(rec), rec);
        rec = withResult(rec, a);
        files.update(rec);
        return view(rec, a);
    }

    /** Saves thread colours (null keeps the current ones) and sequin stops, then re-checks (spec: Thread colours). */
    @Transactional
    public FileView setColors(UUID id, List<StopColor> colors, List<Integer> sequinStops) throws DstFormatException {
        FileRecord old = files.get(id);
        DstFile dst = read(old);
        int stops = DesignInterpreter.interpret(dst, InterpretOptions.DEFAULT).stops().size();
        if (colors == null) {
            colors = old.stopColors();
        } else {
            if (colors.size() != stops) {
                throw new IllegalArgumentException("This file has " + stops + " colour stops; send one thread for each.");
            }
            colors.forEach(StopColor::validate);
            colors = colors.stream().map(c -> new StopColor(c.color().toUpperCase(), c.name().trim(), c.guessed())).toList();
        }
        List<Integer> seq = sequinStops == null ? List.of() : List.copyOf(new HashSet<>(sequinStops)).stream().sorted().toList();
        for (int s : seq) {
            if (s < 0 || s >= stops) {
                throw new IllegalArgumentException("Sequin stop " + (s + 1) + " doesn't exist; this file has " + stops + " colour stops.");
            }
        }
        FileRecord rec = new FileRecord(old.id(), old.name(), old.originalName(), old.storedPath(), old.sizeBytes(),
                old.uploadedAt(), old.profileId(), old.fabric(), colors, seq, old.result(), old.stitches(),
                old.widthMm(), old.heightMm(), old.errors(), old.warnings());
        Analysis a = analyse(dst, rec);
        rec = withResult(rec, a);
        files.update(rec);
        return view(rec, a);
    }

    /**
     * Stitches for drawing. Little-endian: "EMB1", int32 event count, then 12 bytes per event:
     * int32 x, int32 y (0.1 mm, y down), byte event type, byte detected stitch type, int16 colour stop.
     */
    public byte[] stitches(UUID id) throws DstFormatException {
        FileRecord rec = files.get(id);
        Analysis a = analyse(read(rec), rec);
        List<StitchEvent> ev = a.design().events();
        ByteBuffer buf = ByteBuffer.allocate(8 + ev.size() * 12).order(ByteOrder.LITTLE_ENDIAN);
        buf.put(new byte[]{'E', 'M', 'B', '1'}).putInt(ev.size());
        for (int i = 0; i < ev.size(); i++) {
            StitchEvent e = ev.get(i);
            buf.putInt(e.x()).putInt(e.y()).put((byte) e.type().ordinal()).put((byte) a.types().type(i).ordinal())
                    .putShort((short) e.colorStop());
        }
        return buf.array();
    }

    /** A built production sheet and its file name. */
    public record Sheet(byte[] pdf, String fileName) {
    }

    /**
     * Builds the production sheet and logs the export (spec: Production sheet PDF).
     * A trader sheet is refused for a file that fails the checks, or without a trader ID.
     */
    @Transactional
    public Sheet sheet(UUID id, String version, String traderId) throws DstFormatException {
        SheetInput.Version v;
        try {
            v = SheetInput.Version.valueOf(version == null ? "" : version.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Choose the trader or the full version.");
        }
        FileRecord rec = files.get(id);
        Analysis a = analyse(read(rec), rec);
        FileView view = view(rec, a);
        List<SheetInput.Thread> threads = view.stops().stream()
                .map(s -> new SheetInput.Thread(s.color(), s.name(), s.guessed(), s.sequin())).toList();
        String trader = traderId == null ? null : traderId.trim();
        SheetInput in = new SheetInput(v, rec.name().replaceAll("(?i)\\.dst$", ""), rec.name(), java.time.LocalDate.now(),
                a.profile(), rec.fabric(), a.design(), a.report(), a.summary(), RunTimeSettings.DEFAULT, threads,
                trader, sheetFooter);
        byte[] pdf;
        try {
            pdf = ProductionSheet.build(in);
        } catch (IllegalStateException e) {
            throw new IllegalArgumentException(e.getMessage());
        }
        files.logExport(id, v.name(), v == SheetInput.Version.TRADER ? trader : null);
        return new Sheet(pdf, ProductionSheet.fileName(rec.name(), in.date(), v));
    }

    public List<FileStore.Export> exports(UUID id) {
        files.get(id);
        return files.exports(id);
    }

    // ---- helpers ---------------------------------------------------------------------------

    private Analysis analyse(DstFile dst, FileRecord rec) {
        MachineProfile profile = rec.profileId() == null ? null : profiles.get(rec.profileId()).profile();
        int trimJumps = profile == null ? InterpretOptions.DEFAULT.trimJumps() : profile.trimJumps();
        var seq = rec.sequinStops() == null ? java.util.Set.<Integer>of() : new HashSet<>(rec.sequinStops());
        Design design = DesignInterpreter.interpret(dst, new InterpretOptions(trimJumps, seq));
        // colours count as known only when every stop has a real thread (spec: guessed colours are marked)
        List<String> keys = rec.stopColors() == null || rec.stopColors().size() != design.stops().size()
                || rec.stopColors().stream().anyMatch(StopColor::guessed)
                ? null : rec.stopColors().stream().map(StopColor::color).toList();
        CheckReport report = Checker.run(new Checker.Input(dst, design, profile, Limits.DEFAULT, keys));
        Summary summary = Summary.of(design, Limits.DEFAULT, RunTimeSettings.DEFAULT);
        return new Analysis(dst, design, report, summary, Checker.classify(design, Limits.DEFAULT), profile);
    }

    private static FileRecord withResult(FileRecord r, Analysis a) {
        return new FileRecord(r.id(), r.name(), r.originalName(), r.storedPath(), r.sizeBytes(), r.uploadedAt(),
                r.profileId(), r.fabric(), r.stopColors(), r.sequinStops(), a.report().result().name(),
                a.summary().stitches(), a.summary().widthMm(), a.summary().heightMm(),
                (int) a.report().errorCount(), (int) a.report().warningCount());
    }

    private static FileView view(FileRecord rec, Analysis a) {
        List<FileView.Stop> stops = new ArrayList<>();
        for (ColorStop s : a.design().stops()) {
            StopColor c = rec.stopColors() != null && rec.stopColors().size() == a.design().stops().size()
                    ? rec.stopColors().get(s.index()) : StopColor.guess(s.index());
            stops.add(new FileView.Stop(s.index(), c.color(), c.name(), c.guessed(), s.sequin(), s.isEmpty(),
                    s.stitches(), s.sequinDrops(), s.trims()));
        }
        CheckReport r = a.report();
        return new FileView(rec.id(), rec.name(), rec.uploadedAt(), rec.sizeBytes(), rec.profileId(),
                a.profile() == null ? null : a.profile().name(), rec.fabric(), r.result().name(),
                r.errorCount(), r.warningCount(), r.passedCount(), a.summary(), RunTimeSettings.DEFAULT,
                a.design().events().size(), stops, r.alerts(), r.statuses());
    }

    private DstFile read(FileRecord rec) throws DstFormatException {
        try {
            return DstReader.read(Files.readAllBytes(Path.of(rec.storedPath())));
        } catch (IOException e) {
            throw new UncheckedIOException("The saved copy of " + rec.name() + " can't be read.", e);
        }
    }

    /** Same name uploaded again: both kept, the newer gets "(2)", "(3)"... (spec: edge cases). */
    private String uniqueName(String name) {
        if (!files.nameTaken(name)) {
            return name;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int n = 2; ; n++) {
            String candidate = base + " (" + n + ")" + ext;
            if (!files.nameTaken(candidate)) {
                return candidate;
            }
        }
    }

    static String cleanName(String original) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).trim();
        n = n.replaceAll("[\\p{Cntrl}]", "");
        if (n.length() > 120) {
            n = n.substring(n.length() - 120);
        }
        return n.isEmpty() ? "design.dst" : n;
    }

    private static void write(Path path, byte[] data) {
        try {
            Files.write(path, data);
        } catch (IOException e) {
            throw new UncheckedIOException("The file couldn't be saved. Try again.", e);
        }
    }

    private static void delete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // nothing more to do; the record wasn't saved
        }
    }
}
