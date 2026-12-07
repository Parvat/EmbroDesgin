package com.embro.engine.model;

import java.util.Set;

/**
 * How to read jump runs, which depends on the machine.
 *
 * @param trimJumps   a run of this many jump records or more is a trim (spec default 3; set per machine profile)
 * @param sequinStops 0-based colour stops sewn on a sequin needle; on these, 1 jump = sequin A, 2 jumps = sequin B
 */
public record InterpretOptions(int trimJumps, Set<Integer> sequinStops) {

    /** Spec default: 3 jumps = trim, no sequin stops marked. */
    public static final InterpretOptions DEFAULT = new InterpretOptions(3, Set.of());

    public InterpretOptions {
        if (trimJumps < 1) {
            throw new IllegalArgumentException("trimJumps must be at least 1");
        }
        sequinStops = Set.copyOf(sequinStops);
    }
}
