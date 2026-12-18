package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Census;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Matchmaking;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Marriages between villages (decision vida-social-e-gente-propria §8.7): a village's census only
 * knows its own people, but villages know each other through the network. Two villages that are
 * kin (of the same line: a colony, its mother village, the kingdom they make) or friendly
 * neighbours (affinity at least {@link NetworkSettings#roadAffinity()}, within
 * {@link NetworkSettings#neighbourRadius()}) match their single people now and then:
 * <ul>
 *   <li>a single who has no one at home they could marry ({@link Matchmaking#kind} finds no match
 *       among the village's other singles) may marry someone of the other village;</li>
 *   <li>two singles of houses of standing may marry for an alliance (noble or arranged), as the
 *       lords of Mount &amp; Blade do, lonely or not.</li>
 * </ul>
 * The kind is the one {@link Matchmaking#kind} gives the pair. One of the two moves to the other's
 * village, the same person (the same id, name and family): the one of a lesser house; between equals,
 * as the couple chooses (drawn from who they are, as the bride's choice). The wedding goes into both
 * registers and chronicles; an alliance warms the two villages' relation ({@link #ALLIANCE}), lovers of
 * feuding houses who run off cool it ({@link #FEUD}), and run off they do: both are away for some days
 * in the village they will live in ({@link Census#comeBack}).
 *
 * <p>Deterministic, and off every village's own random stream and the census's: each pair of
 * villages is weighed once every {@link #EVERY_DAYS}, on a day drawn from the pair, with a draw seeded
 * from the pair and the day. At most one marriage per pair and week, and never one that leaves a
 * village with fewer than {@link #KEEP_AT_HOME} people.
 */
public final class Intermarriage {

    /** Each pair of villages is weighed once in this many days. */
    public static final long EVERY_DAYS = 7;
    /** At most this many singles of each village are weighed. */
    public static final int CANDIDATES = 20;
    /** A spouse never leaves a village that would keep fewer people than this. */
    public static final int KEEP_AT_HOME = 3;
    /** Affinity two villages gain from an alliance of their houses... */
    public static final int ALLIANCE = 5;
    /** ...and lose when lovers of feuding houses run off across them. */
    public static final int FEUD = 3;
    /** Chronicle keys: one of ours married into another village (or someone came to marry here); an alliance; a feud crossed. */
    public static final String ABROAD = "wedding_abroad";
    public static final String ALLIED = "wedding_alliance";
    public static final String FEUDING = "wedding_feud";

    private Intermarriage() {
    }

    /**
     * A marriage between two villages: who moved from where to where, to marry whom, and what it did
     * to the villages' relation.
     */
    public record Union(VillageId from, VillageId to, InhabitantId mover, InhabitantId spouse, Wedding wedding, boolean alliance,
                        boolean feud) {

        public Union {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(mover, "mover");
            Objects.requireNonNull(spouse, "spouse");
            Objects.requireNonNull(wedding, "wedding");
        }
    }

    /** The marriages between villages on {@code day}, made: weighed pair by pair of villages, in village order. */
    public static List<Union> run(VillageNetwork network, NavigableMap<VillageId, Village> villages, NetworkSettings settings, long day) {
        var unions = new ArrayList<Union>();
        var ids = List.copyOf(villages.keySet());
        for (int i = 0; i < ids.size(); i++) {
            for (int j = i + 1; j < ids.size(); j++) {
                var link = Link.between(ids.get(i), ids.get(j));
                if (!due(link, day) || !kindred(network, villages, settings, link)) {
                    continue;
                }
                match(villages.get(link.first()), villages.get(link.second()), random(link, day), day).ifPresent(union -> {
                    settle(network, villages, settings, link, union, day);
                    unions.add(union);
                });
            }
        }
        return unions;
    }

    /** Whether {@code link}'s villages weigh their singles on {@code day}: once every {@link #EVERY_DAYS}, on a day of their own. */
    public static boolean due(Link link, long day) {
        return Math.floorMod(day + salt(link), EVERY_DAYS) == 0;
    }

    /** Whether the two villages of {@code link} marry their people to each other: of one line, or friendly neighbours. */
    static boolean kindred(VillageNetwork network, NavigableMap<VillageId, Village> villages, NetworkSettings settings, Link link) {
        var book = network.colonies();
        if (book.lineOf(link.first()).equals(book.lineOf(link.second()))) {
            return true;
        }
        var first = villages.get(link.first());
        var second = villages.get(link.second());
        long radius = settings.neighbourRadius();
        return network.affinity(link) >= settings.roadAffinity()
                && first.site().center().horizontalDistanceSquared(second.site().center()) <= radius * radius;
    }

    /**
     * The likeliest couple of {@code a} and {@code b} worth marrying across, if any: one of the two is
     * lonely at home, or both are of standing and marry for an alliance. Nothing is changed.
     */
    static Optional<Union> match(Village a, Village b, SimRandom random, long day) {
        var singlesA = weighed(a.census().singles(day, true), random);
        var singlesB = weighed(b.census().singles(day, true), random);
        if (singlesA.isEmpty() || singlesB.isEmpty()) {
            return Optional.empty();
        }
        var lonelyA = lonely(a.census(), singlesA, day);
        var lonelyB = lonely(b.census(), singlesB, day);
        boolean cleric = a.census().hasCleric() || b.census().hasCleric();
        Union best = null;
        int bestWeight = Integer.MIN_VALUE;
        for (var x : singlesA) {
            for (var y : singlesB) {
                int affection = Matchmaking.affection(x.person().id(), y.person().id());
                boolean feud = Matchmaking.feud(x.person().family(), y.person().family());
                var kind = Matchmaking.kind(situation(x, y, affection, feud, cleric, a.census(), b.census()));
                if (kind.isEmpty()) {
                    continue;
                }
                boolean alliance = x.standing() && y.standing() && (kind.get() == Wedding.Kind.NOBLE || kind.get() == Wedding.Kind.ARRANGED);
                if (!alliance && !lonelyA.contains(x.person().id()) && !lonelyB.contains(y.person().id())) {
                    continue;
                }
                int weight = Matchmaking.weight(kind.get(), affection, alliance) + random.nextInt(Matchmaking.CHANCE + 1);
                if (weight <= bestWeight) {
                    continue;
                }
                var moving = mover(x, y);
                Village from = moving == x ? a : b;
                if (from.population() - 1 < KEEP_AT_HOME) {
                    moving = moving == x ? y : x;
                    from = moving == x ? a : b;
                    if (from.population() - 1 < KEEP_AT_HOME) {
                        continue;
                    }
                }
                var to = from == a ? b : a;
                var staying = moving == x ? y : x;
                var wedding = new Wedding(staying.person().id(), staying.person().given(), moving.person().id(), moving.person().given(),
                        kind.get(), day, affection, false, -1, from.name());
                best = new Union(from.id(), to.id(), moving.person().id(), staying.person().id(), wedding, alliance,
                        feud && kind.get() == Wedding.Kind.ELOPEMENT);
                bestWeight = weight;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Which of the two moves: the one of a lesser house goes to the house of standing; between equals,
     * the couple chooses (drawn from who the two are: the bride's choice, the same either way round).
     */
    static Matchmaking.Single mover(Matchmaking.Single x, Matchmaking.Single y) {
        if (x.standing() != y.standing()) {
            return x.standing() ? y : x;
        }
        var low = x.person().id().compareTo(y.person().id()) <= 0 ? x : y;
        var high = low == x ? y : x;
        long mixed = low.person().id().value().getMostSignificantBits() * 0xBF58476D1CE4E5B9L
                ^ high.person().id().value().getLeastSignificantBits() * 0x94D049BB133111EBL;
        mixed ^= mixed >>> 31;
        return Math.floorMod(mixed, 2L) == 0 ? low : high;
    }

    /** The union made: the mover leaves one census and comes into the other, both registers and chronicles, the relation. */
    private static void settle(VillageNetwork network, NavigableMap<VillageId, Village> villages, NetworkSettings settings, Link link,
                               Union union, long day) {
        var from = villages.get(union.from());
        var to = villages.get(union.to());
        var mover = from.census().marryAway(union.mover(), union.wedding().abroadIn(to.name()), day);
        to.census().marryIn(mover, union.spouse(), union.wedding(), day);
        String key = union.alliance() ? ALLIED : union.feud() ? FEUDING : ABROAD;
        from.life().chronicle().record(day, key, 1);
        to.life().chronicle().record(day, key, 1);
        if (union.alliance()) {
            network.adjustAffinity(link, ALLIANCE, settings.maxAffinity());
        } else if (union.feud()) {
            network.adjustAffinity(link, -FEUD, settings.maxAffinity());
        }
    }

    /** At most {@link #CANDIDATES} of {@code singles}, shuffled by the pair's draw. */
    private static List<Matchmaking.Single> weighed(List<Matchmaking.Single> singles, SimRandom random) {
        var shuffled = new ArrayList<>(singles);
        for (int i = shuffled.size() - 1; i > 0; i--) {
            Collections.swap(shuffled, i, random.nextInt(i + 1));
        }
        return List.copyOf(shuffled.subList(0, Math.min(CANDIDATES, shuffled.size())));
    }

    /**
     * The singles of {@code weighed} who could marry none of the village's other singles. A village
     * with more singles than {@link Matchmaking#CANDIDATES} has someone for everyone (and is not
     * searched: the cost stays bounded).
     */
    private static TreeSet<InhabitantId> lonely(Census census, List<Matchmaking.Single> weighed, long day) {
        var lonely = new TreeSet<InhabitantId>();
        var home = census.singles(day, false);
        if (home.size() > Matchmaking.CANDIDATES) {
            return lonely;
        }
        boolean cleric = census.hasCleric();
        for (var single : weighed) {
            boolean anyone = false;
            for (var other : home) {
                if (other.person().id().equals(single.person().id())) {
                    continue;
                }
                int affection = Matchmaking.affection(single.person().id(), other.person().id());
                boolean feud = Matchmaking.feud(single.person().family(), other.person().family());
                if (Matchmaking.kind(situation(single, other, affection, feud, cleric, census, census)).isPresent()) {
                    anyone = true;
                    break;
                }
            }
            if (!anyone) {
                lonely.add(single.person().id());
            }
        }
        return lonely;
    }

    /** What is known of a possible couple {@code x} (of {@code censusX}) and {@code y} (of {@code censusY}). */
    private static Matchmaking.Situation situation(Matchmaking.Single x, Matchmaking.Single y, int affection, boolean feud, boolean cleric,
                                                   Census censusX, Census censusY) {
        var a = x.person();
        var b = y.person();
        boolean kin = censusX.kin(a, b);
        boolean cousins = !kin && cousins(a, b, censusX, censusY);
        return new Matchmaking.Situation(affection, kin, cousins, cleric, feud, x.standing(), y.standing(), x.widowed(), y.widowed(),
                (!x.widowed() || x.mourned()) && (!y.widowed() || y.mourned()), a.inDefense() || b.inDefense());
    }

    /** Whether {@code a} and {@code b} share a grandparent, looking their parents up in either census. */
    private static boolean cousins(Inhabitant a, Inhabitant b, Census censusA, Census censusB) {
        var grandparents = new TreeSet<InhabitantId>();
        for (var parent : a.parents()) {
            find(parent, censusA, censusB).ifPresent(found -> grandparents.addAll(found.parents()));
        }
        for (var parent : b.parents()) {
            var found = find(parent, censusB, censusA);
            if (found.isPresent() && found.get().parents().stream().anyMatch(grandparents::contains)) {
                return true;
            }
        }
        return false;
    }

    private static Optional<Inhabitant> find(InhabitantId id, Census first, Census second) {
        return first.find(id).or(() -> second.find(id));
    }

    private static long salt(Link link) {
        return link.first().value().getMostSignificantBits() ^ Long.rotateLeft(link.second().value().getLeastSignificantBits(), 7);
    }

    private static SimRandom random(Link link, long day) {
        return SimRandom.seeded(salt(link) * 0x9E3779B97F4A7C15L + 0x4D41525259L).fork(day);
    }
}
