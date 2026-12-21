package com.devscafe.citymustgrow.core.defense.cavalry;

import java.util.List;
import java.util.function.Predicate;

/**
 * Whether a mounted troop rides, gets off, goes back to its horse or asks for one (decision
 * arvores-de-tropas §11). A table of rules, read top to bottom: the first that fits decides.
 *
 * <p>The horse goes where the troop's own orders and goals send it (vanilla: the mob riding first
 * steers, its navigation is the horse's); this only says when the saddle is the wrong place to be: a
 * way the horse cannot take (a door, a gap one block wide, a tower's stairs) or a roof too low for a
 * rider, when duty calls there; going to rest. A stroll the horse cannot take is simply given up.
 * Getting off and back on wait a few seconds after the last change ({@link SteedLink#SETTLE_TICKS}),
 * so it does not hop up and down at a door.
 */
public final class Saddle {

    /** Where its horse is, as last looked for. */
    public enum Beast {
        /** It never had one. */
        NONE,
        /** Alive and close enough to get on. */
        BESIDE,
        /** Alive, farther, and it and the horse can walk to each other. */
        NEAR,
        /** Alive, but too far or with no way between them. */
        CUT_OFF,
        /** In a part of the world not loaded: nothing can be told, nothing is done. */
        UNSEEN,
        /** Dead or gone for good. */
        LOST;

        /** Whether there is a horse of its somewhere in the world. */
        boolean kept() {
            return this == BESIDE || this == NEAR || this == CUT_OFF || this == UNSEEN;
        }
    }

    /** Where it is going, if anywhere, and who can get there. */
    public enum Way {
        /** Nowhere in particular, or the horse gets there. */
        OPEN,
        /** Only on foot: a door, a gap one block wide, stairs, a house. */
        FOOT_ONLY,
        /** A roof ahead too low for a rider's head. */
        CRAMPED,
        /** Neither on foot nor on horseback. */
        BARRED;

        boolean barsTheHorse() {
            return this == FOOT_ONLY || this == CRAMPED;
        }
    }

    /** Why it is going there. */
    public enum Purpose {
        /** Strolling, off duty: the way can be given up. */
        IDLE,
        /** An order of the defense, or a target it fights. */
        DUTY
    }

    /** What to do now. */
    public enum Action {
        /** Nothing changes. */
        STAY,
        /** Its troop rides no more: the horse goes back to the stables. */
        RELEASE,
        /** A horse comes with its troop. */
        CALL,
        /** The horse is lost: the village replaces it in time ({@link SteedLink#replacementDue}). */
        REPLACE,
        /** Off the horse, which is left tied where it stands. */
        DISMOUNT,
        /** The stroll it set out on is given up; it stays mounted. */
        DROP_WAY,
        /** Up on the horse beside it. */
        MOUNT,
        /** It walks to its horse, and the horse to it. */
        FETCH
    }

    /**
     * What it knows when it decides.
     *
     * @param wanted  whether its persona rides ({@code mount})
     * @param beast   where its horse is
     * @param riding  whether it is on its horse now
     * @param way     where it is going, and who gets there
     * @param purpose why
     * @param resting asleep, or going to bed or shelter
     * @param settled long enough since it last got on or off
     */
    public record Situation(boolean wanted, Beast beast, boolean riding, Way way, Purpose purpose, boolean resting,
                            boolean settled) {

        public Situation withWanted(boolean wanted) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }

        public Situation withBeast(Beast beast) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }

        public Situation withRiding(boolean riding) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }

        public Situation withWay(Way way) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }

        public Situation withPurpose(Purpose purpose) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }

        public Situation withResting(boolean resting) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }

        public Situation withSettled(boolean settled) {
            return new Situation(wanted, beast, riding, way, purpose, resting, settled);
        }
    }

    /** What it does, and the rule that said so (for the debug commands). */
    public record Decision(Action action, String why) {
    }

    private record Rule(String why, Predicate<Situation> when, Action action) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("its troop rides no more", s -> !s.wanted() && s.beast().kept(), Action.RELEASE),
            new Rule("its troop goes on foot", s -> !s.wanted(), Action.STAY),
            new Rule("its troop comes with a horse", s -> s.beast() == Beast.NONE, Action.CALL),
            new Rule("its horse is lost", s -> s.beast() == Beast.LOST, Action.REPLACE),
            new Rule("off to rest", s -> s.riding() && s.resting(), Action.DISMOUNT),
            new Rule("duty calls where no horse goes",
                    s -> s.riding() && s.way().barsTheHorse() && s.purpose() == Purpose.DUTY && s.settled(), Action.DISMOUNT),
            new Rule("a stroll no horse takes", s -> s.riding() && s.way().barsTheHorse() && s.purpose() == Purpose.IDLE,
                    Action.DROP_WAY),
            new Rule("in the saddle", Situation::riding, Action.STAY),
            new Rule("on foot where it goes", s -> s.resting() || s.way() != Way.OPEN, Action.STAY),
            new Rule("just got off", s -> !s.settled(), Action.STAY),
            new Rule("its horse is beside it", s -> s.beast() == Beast.BESIDE, Action.MOUNT),
            new Rule("its horse is near", s -> s.beast() == Beast.NEAR, Action.FETCH),
            new Rule("its horse is out of reach", s -> true, Action.STAY));

    private Saddle() {
    }

    public static Decision decide(Situation situation) {
        return RULES.stream().filter(rule -> rule.when().test(situation)).findFirst()
                .map(rule -> new Decision(rule.action(), rule.why()))
                .orElseThrow();
    }
}
