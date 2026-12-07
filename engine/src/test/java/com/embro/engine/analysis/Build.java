package com.embro.engine.analysis;

import com.embro.engine.dst.DstFile;
import com.embro.engine.dst.DstReader;
import com.embro.engine.dst.DstRecord;
import com.embro.engine.dst.DstWriter;
import com.embro.engine.model.Design;
import com.embro.engine.model.DesignInterpreter;
import com.embro.engine.model.InterpretOptions;

import java.util.ArrayList;
import java.util.List;

/** Small builder for test designs, in 0.1 mm units. */
final class Build {

    final List<DstRecord> records = new ArrayList<>();

    static Build design() {
        return new Build();
    }

    Build s(int dx, int dy) {
        records.add(DstRecord.stitch(dx, dy));
        return this;
    }

    /** {@code n} stitches of {@code dx} along x. */
    Build run(int n, int dx) {
        for (int i = 0; i < n; i++) {
            s(dx, 0);
        }
        return this;
    }

    Build j(int dx, int dy) {
        records.add(DstRecord.jump(dx, dy));
        return this;
    }

    /** A trim made of 3 jumps, moving {@code dx} in total along x (dx divisible by 3). */
    Build trim(int dx) {
        return j(dx / 3, 0).j(dx / 3, 0).j(dx / 3, 0);
    }

    /** Two lock stitches of 0.9 mm (out and back). */
    Build tie() {
        return s(9, 0).s(-9, 0);
    }

    Build color() {
        records.add(DstRecord.colorChange());
        return this;
    }

    /** Zigzag satin across a column {@code width} wide, {@code n} stitches, 0.4 mm apart. */
    Build satin(int n, int width) {
        int side = 1;
        for (int i = 0; i < n; i++) {
            s(4, side * width);
            side = -side;
        }
        return this;
    }

    DstFile file() throws Exception {
        return DstReader.read(DstWriter.write("t", records));
    }

    Design interpret() throws Exception {
        return DesignInterpreter.interpret(file(), InterpretOptions.DEFAULT);
    }

    CheckReport check() throws Exception {
        return check(null, null);
    }

    CheckReport check(MachineProfile p, List<String> colours) throws Exception {
        DstFile f = file();
        return Checker.run(new Checker.Input(f, DesignInterpreter.interpret(f, InterpretOptions.DEFAULT), p, null, colours));
    }

    static List<Alert> of(CheckReport r, CheckId id) {
        return r.alerts().stream().filter(a -> a.check() == id).toList();
    }
}
