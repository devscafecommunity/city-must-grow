package com.devscafe.citymustgrow.core.tavern;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Who is in a tavern today (decision tavernas-e-mercenarios, fatia «taberna viva»): the people for
 * hire and the travellers are there in body, but not every day and not all of them. Drawn from the
 * world's seed, the tavern and the day alone, so every player finds the same faces all day, and the
 * next day may find others or nobody. It goes by days, never by anyone's level.
 *
 * <ul>
 *   <li>Some days the tavern is quiet ({@link #QUIET_IN} days in six): no band, no companion.</li>
 *   <li>Otherwise each of this week's bands still for hire sends its man in on {@link #BAND_IN}% of
 *   days, at most {@link #MOST_BANDS} at once (more would fill the room); each companion seated there
 *   this week comes down on {@link #COMPANION_IN}% of days, each by their own draw (who else is
 *   in, or was hired since, changes no one's day).</li>
 *   <li>A visitor keeps their own round ({@link #visiting}): at most once in {@code every} days, on
 *   {@code chance}% of rounds, for {@code minStay} to {@code maxStay} days in a row; a quiet day
 *   does not keep a traveller out.</li>
 * </ul>
 */
public final class Presence {

    /** Quiet days in six, when nobody for hire is in. */
    public static final int QUIET_IN = 1;
    /** The chance, in percent, that a band's man is in on a day. */
    public static final int BAND_IN = 60;
    /** The most band men in the tavern at once. */
    public static final int MOST_BANDS = 2;
    /** The chance, in percent, that a seated companion is in on a day. */
    public static final int COMPANION_IN = 70;
    private static final long PRESENCE = 0x50524553L;
    private static final long VISITS = 0x56495354L;

    private Presence() {
    }

    /**
     * Who is in today: the indexes of the bands whose man stands in the tavern, the ids of the
     * companions sitting there, and the visitors staying, each in the order given.
     */
    public record Today(List<Integer> bands, List<String> companions, List<Visitor> visitors) {

        public static final Today NOBODY = new Today(List.of(), List.of(), List.of());

        public Today {
            bands = List.copyOf(bands);
            companions = List.copyOf(companions);
            visitors = List.copyOf(visitors);
        }

        /** Whether nobody at all is in (but the keeper). */
        public boolean empty() {
            return bands.isEmpty() && companions.isEmpty() && visitors.isEmpty();
        }
    }

    /**
     * Who of {@code bands} (this week's, still for hire), {@code seated} (this week's companions
     * there) and {@code visitors} (every kind there is) is in the tavern of {@code tavern} on {@code day}.
     */
    public static Today of(long worldSeed, VillageId tavern, long day, Collection<MercenaryBand> bands,
                           Collection<Companion> seated, Collection<Visitor> visitors) {
        var random = random(worldSeed ^ PRESENCE, tavern, day);
        var staying = visitors.stream().filter(visitor -> visiting(visitor, worldSeed, tavern, day))
                .sorted(Comparator.comparing(visitor -> visitor.id().toString())).toList();
        if (random.nextInt(6) < QUIET_IN) {
            return new Today(List.of(), List.of(), staying);
        }
        // Each draws their own day: who else is in (a band hired since, a companion taken) changes no one's.
        var in = new ArrayList<Integer>();
        bands.stream().sorted(Comparator.comparingInt(MercenaryBand::index)).forEach(band -> {
            if (random.fork(band.index()).nextInt(100) < BAND_IN && in.size() < MOST_BANDS) {
                in.add(band.index());
            }
        });
        var sitting = new ArrayList<String>();
        seated.stream().sorted(Comparator.comparing(Companion::id)).forEach(companion -> {
            if (random.fork(companion.id().hashCode()).nextInt(100) < COMPANION_IN) {
                sitting.add(companion.id());
            }
        });
        return new Today(in, sitting, staying);
    }

    /**
     * Whether {@code visitor} stays at the tavern of {@code tavern} on {@code day}: the days are cut
     * into rounds of {@code every}; in a round they come with their chance, on a day of it drawn so
     * that their stay ends within the round, and stay a drawn number of days.
     */
    public static boolean visiting(Visitor visitor, long worldSeed, VillageId tavern, long day) {
        long round = Math.floorDiv(day, visitor.every());
        var random = random(worldSeed ^ VISITS, tavern, round).fork(visitor.id().toString().hashCode());
        if (random.nextInt(100) >= visitor.chance()) {
            return false;
        }
        int stay = visitor.minStay() + random.nextInt(visitor.maxStay() - visitor.minStay() + 1);
        long arrives = round * visitor.every() + random.nextInt(visitor.every() - stay + 1);
        return day >= arrives && day < arrives + stay;
    }

    private static SimRandom random(long seed, VillageId tavern, long when) {
        return SimRandom.seeded(seed).fork(tavern.value().getMostSignificantBits())
                .fork(tavern.value().getLeastSignificantBits()).fork(when);
    }
}
