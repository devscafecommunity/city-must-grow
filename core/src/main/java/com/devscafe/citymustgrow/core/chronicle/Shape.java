package com.devscafe.citymustgrow.core.chronicle;

import java.util.List;
import java.util.function.LongFunction;

/** How a chronicle entry's amount goes into its phrase, and how two of the same day add up. */
enum Shape {
    /** Nothing but that it happened. */
    NONE(amount -> List.of(), true),
    /** How many. */
    NUMBER(amount -> List.of(Arg.number(amount)), true),
    /** The level reached. */
    LEVEL(amount -> List.of(Arg.level(amount)), false),
    /** The level fallen from, and the one fallen to. */
    FALL(amount -> List.of(Arg.level(amount + 1), Arg.level(amount)), false);

    private final LongFunction<List<Arg>> args;
    private final boolean adds;

    Shape(LongFunction<List<Arg>> args, boolean adds) {
        this.args = args;
        this.adds = adds;
    }

    List<Arg> args(long amount) {
        return args.apply(amount);
    }

    /** Two entries of the same day: counts add up, a level is the later one. */
    long merge(long earlier, long later) {
        return adds ? earlier + later : later;
    }
}
