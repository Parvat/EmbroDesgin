package com.embro.engine.analysis;

import com.embro.engine.model.Design;
import org.junit.jupiter.api.Test;

import static com.embro.engine.analysis.Build.design;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/** Spec: Left: summary; production sheet run time breakdown. */
class SummaryTest {

    @Test
    void countsSizesAndLengths() throws Exception {
        Design d = design().run(4, 30).color().trim(300).run(2, 10).interpret();
        Summary s = Summary.of(d, null, null);
        assertThat(s.widthMm()).isEqualTo(44.0);
        assertThat(s.heightMm()).isEqualTo(0.0);
        assertThat(s.stitches()).isEqualTo(6);
        assertThat(s.colors()).isEqualTo(2);
        assertThat(s.colorChanges()).isEqualTo(1);
        assertThat(s.trims()).isEqualTo(1);
        assertThat(s.jumps()).isZero();
        assertThat(s.averageStitchMm()).isCloseTo((4 * 3.0 + 2 * 1.0) / 6, within(1e-9));
        assertThat(s.longestStitchMm()).isEqualTo(3.0);
        assertThat(s.startOffsetMm()).isEqualTo(22.0);
    }

    @Test
    void runTimeAddsSewingStopsTrimsAndSequins() throws Exception {
        Design d = design().run(850, 1).color().trim(300).run(1, 1).interpret();
        Summary s = Summary.of(d, Limits.DEFAULT, new RunTimeSettings(851, 600, 10, 8));
        assertThat(s.sewingSeconds()).isCloseTo(60.0, within(1e-9));
        assertThat(s.colorStopSeconds()).isEqualTo(10.0);
        assertThat(s.trimSeconds()).isEqualTo(8.0);
        assertThat(s.sequinSeconds()).isZero();
        assertThat(s.runTimeSeconds()).isCloseTo(78.0, within(1e-9));
    }

    @Test
    void sharesAddUpToOne() throws Exception {
        Design d = design().tie().satin(20, 30).run(10, 30).tie().interpret();
        Summary s = Summary.of(d, null, null);
        assertThat(s.satinShare() + s.fillShare() + s.runShare()).isCloseTo(1.0, within(1e-9));
        assertThat(Summary.stitchesPerStop(d)).containsExactly(34);
    }

    @Test
    void emptyDesignGivesZeros() throws Exception {
        Summary s = Summary.of(design().interpret(), null, null);
        assertThat(s.stitches()).isZero();
        assertThat(s.averageStitchMm()).isZero();
        assertThat(s.startOffsetMm()).isZero();
        assertThat(s.colors()).isZero();
    }

    @Test
    void settingsRejectNonsense() {
        assertThatThrownBy(() -> new RunTimeSettings(0, 600, 10, 8)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunTimeSettings(850, 0, 10, 8)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunTimeSettings(850, 600, -1, 8)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunTimeSettings(850, 600, 10, -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
