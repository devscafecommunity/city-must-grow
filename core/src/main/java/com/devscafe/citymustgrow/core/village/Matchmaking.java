package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Temper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Who of a village's single people marries whom, and what kind of marriage it is (decision
 * vida-social-e-gente-propria §8). It replaces the census's old random pairing: pairs are weighed by
 * how the two get on ({@link Bond}, {@link Temper}), what their houses are (one holding an office is
 * a house of standing), whether the two houses feud ({@link #feud}), whether they are cousins and
 * whether one is widowed; the kind follows from that ({@link #kind}). Strong love matches come
 * first; interest and need pull too ({@link #weight}), so not every marriage is for love.
 *
 * <p>Deterministic: the only draw is the census's own stream (handed in), which shuffles the
 * candidates and adds a little chance to each pair's weight; fondness itself comes from who the two
 * are. Bounded: at most {@link #CANDIDATES} singles are weighed at a time, so a crowded census
 * costs no more than a small one.
 */
public final class Matchmaking {

    /** At most this many singles are weighed in one match. */
    public static final int CANDIDATES = 40;
    /** A widow or widower does not marry again for this many days after the loss. */
    public static final long MOURNING_DAYS = 7;
    /** What friends start a marriage with; rivals; neither. */
    static final int FRIENDS = 45;
    static final int RIVALS = -35;
    static final int STRANGERS = 10;
    /** From this fondness two of standing marry for love; below, the houses arrange it. */
    static final int NOBLE_LOVE = 25;
    /** From this fondness a widow or widower remarries for love; below, for convenience. */
    static final int REMARRY_LOVE = 25;
    /** Lovers whose houses are rivals run off from this fondness on; below it they give each other up. */
    static final int ELOPE_LOVE = 35;
    /** Below this a defender's match is one of convenience (protection). */
    static final int PROTECTION_BELOW = 15;
    /** From this fondness one of standing marries one of no standing for love. */
    static final int MIXED_LOVE = 15;
    /** From this fondness plain folk marry for love; down to {@link #ELDER_MATCH} the elder matches them. */
    static final int PLAIN_LOVE = 5;
    static final int ELDER_MATCH = -25;
    /** Cousins wed by dispensation only from this fondness. */
    static final int COUSINS_LOVE = 0;
    /** The chance added to each pair's weight: up to this much. */
    public static final int CHANCE = 25;

    private Matchmaking() {
    }

    /** One of the single people as the matchmaking weighs them. */
    public record Single(Inhabitant person, boolean standing, boolean widowed, boolean mourned) {
    }

    /** What is known of a possible couple. */
    public record Situation(int affection, boolean kin, boolean cousins, boolean cleric, boolean feud, boolean standingA,
                            boolean standingB, boolean widowedA, boolean widowedB, boolean mourned, boolean protector) {
    }

    /** A couple to wed: the two, the kind and the fondness of the day. */
    public record Match(Inhabitant first, Inhabitant second, Wedding.Kind kind, int affection) {
    }

    /**
     * The kind of marriage a couple in {@code situation} would make, or none if they would not marry:
     * close kin never; cousins only with a cleric to give the dispensation; a widow only after the
     * mourning; lovers whose houses are rivals run off; houses of standing marry for love or arrange
     * it; a defender with little fondness offers protection; plain folk marry for love, or the elder
     * matches them.
     */
    public static Optional<Wedding.Kind> kind(Situation situation) {
        int affection = situation.affection();
        if (situation.kin()) {
            return Optional.empty();
        }
        if (situation.cousins()) {
            return situation.cleric() && affection >= COUSINS_LOVE ? Optional.of(Wedding.Kind.DISPENSATION) : Optional.empty();
        }
        if (situation.widowedA() || situation.widowedB()) {
            if (!situation.mourned()) {
                return Optional.empty();
            }
            return Optional.of(affection >= REMARRY_LOVE ? Wedding.Kind.REMARRIAGE : Wedding.Kind.CONVENIENCE);
        }
        if (situation.feud()) {
            return affection >= ELOPE_LOVE ? Optional.of(Wedding.Kind.ELOPEMENT) : Optional.empty();
        }
        if (situation.protector() && affection < PROTECTION_BELOW) {
            return Optional.of(Wedding.Kind.CONVENIENCE);
        }
        if (situation.standingA() && situation.standingB()) {
            return Optional.of(affection >= NOBLE_LOVE ? Wedding.Kind.NOBLE : Wedding.Kind.ARRANGED);
        }
        if (situation.standingA() || situation.standingB()) {
            return Optional.of(affection >= MIXED_LOVE ? Wedding.Kind.VILLAGE : Wedding.Kind.ARRANGED);
        }
        if (affection >= PLAIN_LOVE) {
            return Optional.of(Wedding.Kind.VILLAGE);
        }
        return affection >= ELDER_MATCH ? Optional.of(Wedding.Kind.ARRANGED) : Optional.empty();
    }

    /**
     * How fond of each other {@code a} and {@code b} are, −100 to 100: friends or rivals from the start,
     * how their tempers suit, and a little that is only theirs. The same either way round.
     */
    public static int affection(InhabitantId a, InhabitantId b) {
        int bond = switch (Bond.between(a, b)) {
            case FRIENDS -> FRIENDS;
            case RIVALS -> RIVALS;
            case NONE -> STRANGERS;
        };
        return Math.clamp(bond + tempers(Temper.of(a), Temper.of(b)) + own(a, b), -Wedding.MOST, Wedding.MOST);
    }

    /** How two tempers suit each other. */
    static int tempers(Temper a, Temper b) {
        if (a == b) {
            return switch (a) {
                case CHEERFUL -> 10;
                case WISE -> 5;
                case SHY -> 0;
                case CHATTY -> -5;
                case GRUFF -> -10;
            };
        }
        var pair = new TreeSet<>(List.of(a, b));
        var low = pair.first();
        var high = pair.last();
        if (low == Temper.CHEERFUL && high == Temper.SHY || low == Temper.SHY && high == Temper.CHATTY) {
            return 8;
        }
        if (low == Temper.GRUFF && high == Temper.WISE) {
            return 5;
        }
        if (low == Temper.CHEERFUL && high == Temper.GRUFF || low == Temper.CHATTY && high == Temper.WISE) {
            return -5;
        }
        return 0;
    }

    /** What is only the two's: −15 to 15. */
    private static int own(InhabitantId a, InhabitantId b) {
        var low = a.value().compareTo(b.value()) <= 0 ? a : b;
        var high = low == a ? b : a;
        long mixed = low.value().getLeastSignificantBits() * 0xD1B54A32D192ED03L ^ high.value().getMostSignificantBits()
                ^ high.value().getLeastSignificantBits() * 0xAEF17502108EF2D9L ^ low.value().getMostSignificantBits();
        mixed ^= mixed >>> 33;
        mixed *= 0xFF51AFD7ED558CCDL;
        mixed ^= mixed >>> 33;
        return (int) Math.floorMod(mixed, 31L) - 15;
    }

    /**
     * Up to {@code wanted} couples among {@code singles} on {@code day}, the likeliest first, none of
     * them in two. {@code cousins} says who are cousins; {@code cleric} whether the village has one to
     * give a dispensation. {@code random} is the census's own stream.
     */
    public static List<Match> match(List<Single> singles, int wanted, boolean cleric, Cousins cousins, Kin kin, SimRandom random) {
        var shuffled = new ArrayList<>(singles);
        for (int i = shuffled.size() - 1; i > 0; i--) {
            Collections.swap(shuffled, i, random.nextInt(i + 1));
        }
        var weighed = shuffled.subList(0, Math.min(CANDIDATES, shuffled.size()));
        record Candidate(Match match, int weight, int order) {
        }
        var candidates = new ArrayList<Candidate>();
        for (int i = 0; i < weighed.size(); i++) {
            for (int j = i + 1; j < weighed.size(); j++) {
                var a = weighed.get(i);
                var b = weighed.get(j);
                int affection = affection(a.person().id(), b.person().id());
                boolean feud = feud(a.person().family(), b.person().family());
                var situation = new Situation(affection, kin.of(a.person(), b.person()), cousins.of(a.person(), b.person()), cleric,
                        feud, a.standing(), b.standing(), a.widowed(), b.widowed(),
                        (!a.widowed() || a.mourned()) && (!b.widowed() || b.mourned()),
                        a.person().inDefense() || b.person().inDefense());
                var kind = kind(situation);
                if (kind.isPresent()) {
                    int weight = weight(kind.get(), affection, a.standing() && b.standing()) + random.nextInt(CHANCE + 1);
                    candidates.add(new Candidate(new Match(a.person(), b.person(), kind.get(), affection), weight, candidates.size()));
                }
            }
        }
        candidates.sort(Comparator.comparingInt((Candidate candidate) -> -candidate.weight()).thenComparingInt(Candidate::order));
        var taken = new TreeSet<InhabitantId>();
        var matches = new ArrayList<Match>();
        for (var candidate : candidates) {
            if (matches.size() >= wanted) {
                break;
            }
            var match = candidate.match();
            if (!taken.contains(match.first().id()) && !taken.contains(match.second().id())) {
                taken.add(match.first().id());
                taken.add(match.second().id());
                matches.add(match);
            }
        }
        return matches;
    }

    /**
     * How strongly a couple is pulled together: lovers by their fondness; a match of interest by the
     * interest itself (an alliance of two houses of standing more), so arranged marriages and ones of
     * need happen beside the love matches, as they did.
     */
    public static int weight(Wedding.Kind kind, int affection, boolean alliance) {
        return switch (kind) {
            case ARRANGED -> INTEREST + (alliance ? ALLIANCE : 0);
            case CONVENIENCE -> NEED;
            default -> affection + LOVE;
        };
    }

    /** The pull of love besides fondness; of an arranged match; of an alliance; of need. */
    static final int LOVE = 10;
    static final int INTEREST = 30;
    static final int ALLIANCE = 15;
    static final int NEED = 35;

    /**
     * Whether the houses {@code a} and {@code b} (family names) feud: as people are friends or rivals
     * from the start, so are houses, drawn from their names. A house never feuds with itself.
     */
    public static boolean feud(String a, String b) {
        return !a.equals(b) && Bond.between(house(a), house(b)) == Bond.RIVALS;
    }

    private static InhabitantId house(String family) {
        return new InhabitantId(java.util.UUID.nameUUIDFromBytes(("house:" + family).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    /** Who are cousins (they share a grandparent). */
    @FunctionalInterface
    public interface Cousins {
        boolean of(Inhabitant a, Inhabitant b);
    }

    /** Who are close kin (parent and child, or siblings), who never marry. */
    @FunctionalInterface
    public interface Kin {
        boolean of(Inhabitant a, Inhabitant b);
    }
}
