package com.embro.engine.analysis;

import com.embro.engine.model.Design;
import org.junit.jupiter.api.Test;

import static com.embro.engine.analysis.Build.design;
import static org.assertj.core.api.Assertions.assertThat;

/** Spec: stitch type, marked as detected (summary bar and stitch details). */
class StitchClassifierTest {

    @Test
    void zigzagIsSatin() throws Exception {
        Design d = design().tie().satin(20, 30).tie().interpret();
        StitchClassifier.Result r = Checker.classify(d, null);
        assertThat(r.share(StitchType.SATIN)).isGreaterThan(0.8);
        assertThat(r.satinColumns()).singleElement().satisfies(c -> assertThat(c.medianLength()).isBetween(30.0, 31.0));
    }

    @Test
    void straightStitchesAreRunningAndTiesAreFound() throws Exception {
        Design d = design().tie().run(10, 30).tie().interpret();
        StitchClassifier.Result r = Checker.classify(d, Limits.DEFAULT);
        assertThat(r.type(0)).isEqualTo(StitchType.TIE);
        assertThat(r.type(1)).isEqualTo(StitchType.TIE);
        assertThat(r.type(2)).isEqualTo(StitchType.RUN);
        assertThat(r.share(StitchType.RUN)).isEqualTo(1.0);
    }

    @Test
    void rowsWithTurnsAreFill() throws Exception {
        Build b = design().tie();
        for (int row = 0; row < 6; row++) {
            int dir = row % 2 == 0 ? 1 : -1;
            b.run(4, 40 * dir).s(0, 4);
        }
        Design d = b.tie().interpret();
        assertThat(Checker.classify(d, null).share(StitchType.FILL)).isGreaterThan(0.7);
    }

    @Test
    void nonStitchEventsHaveNoType() throws Exception {
        Design d = design().tie().run(3, 30).trim(300).run(3, 30).interpret();
        StitchClassifier.Result r = Checker.classify(d, null);
        assertThat(r.type(5)).isEqualTo(StitchType.NONE);
        assertThat(design().interpret().events()).hasSize(1);
        assertThat(Checker.classify(design().interpret(), null).share(StitchType.SATIN)).isZero();
    }

    @Test
    void zeroLengthStitchesDontBreakTheTurnTest() throws Exception {
        Design d = design().tie().run(3, 30).s(0, 0).run(3, 30).tie().interpret();
        assertThat(Checker.classify(d, null).share(StitchType.RUN)).isEqualTo(1.0);
    }
}
