package com.devscafe.citymustgrow.core.village;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * A marriage as the village remembers it (decision vida-social-e-gente-propria §8): who married
 * whom, what kind of marriage it was, the day, how fond of each other they were that day, and the
 * day it ended (a spouse died). The census keeps these as its register, so the village's people can
 * tell of them: the miller's daughter who ran off with the woodcutter, the pair who married for
 * bread and came to love each other, the love match that soured.
 *
 * <p>How the couple fares later is not kept but worked out ({@link #harmony}): from the fondness of
 * the wedding day, a drift that is the couple's own (drawn from who the two are) and the kind of
 * marriage. Nothing about it is random at run time, so it costs nothing to keep and is the same in
 * every telling.
 *
 * @param first      the one of the village (for a player's marriage, the villager)
 * @param firstName  their given name on the day, kept for the telling after they are gone
 * @param second     the other; for a player's marriage, the player (an id the census does not know)
 * @param secondName their given name on the day (a player's name for a player)
 * @param kind       what kind of marriage it was
 * @param day        the day of the wedding
 * @param affection  how fond of each other they were that day, −100 to 100
 * @param outsider   whether {@code second} is from outside the village (a player)
 * @param ended      the day it ended (a spouse died or left); −1 while it lasts
 * @param abroad     for a marriage between two villages (§8.7), the name of the other village, as the
 *                   village whose register this is tells it; empty for a marriage at home
 */
public record Wedding(InhabitantId first, String firstName, InhabitantId second, String secondName, Kind kind, long day,
                      int affection, boolean outsider, long ended, String abroad) {

    /** Fondness is this far either way at most. */
    public static final int MOST = 100;
    /** A marriage is the talk of the village this many days after the wedding. */
    public static final long RECENT_DAYS = 7;
    /** Fondness drifts by the couple's drift once every this many days. */
    public static final long DRIFT_DAYS = 5;
    /** From this fondness on they are happy... */
    public static final int HAPPY_AT = 40;
    /** ...and below this, unhappy. */
    public static final int UNHAPPY_BELOW = 0;
    /** An eloped couple's families forgive them this long after, if the marriage is not unhappy. */
    public static final long FORGIVEN_AFTER_DAYS = 20;
    /** A couple that ran off stays away at least this many days... */
    public static final int AWAY_LEAST_DAYS = 3;
    /** ...and at most this many. */
    public static final int AWAY_MOST_DAYS = 10;

    /**
     * The kinds of marriage a medieval village knows, as Kingdom Come and Mount &amp; Blade have them:
     * not every marriage is a noble one with a dowry.
     */
    public enum Kind {
        /** A long courtship, the family's blessing and a dowry for the village: the houses of standing. */
        NOBLE(true, true, 0),
        /** Plain folk: a short courtship, a gift to the family and a feast at the bell. */
        VILLAGE(true, false, 1),
        /** Without the family's blessing: they run off and come back wed; the families are angry. */
        ELOPEMENT(true, true, 0),
        /** The families (or the elder) match them for an alliance; fondness may come or not. */
        ARRANGED(false, true, 3),
        /** For protection or bread rather than love: a widow and a guard, someone in need. */
        CONVENIENCE(false, true, 2),
        /** A widow or widower who marries again once the mourning is over. */
        REMARRIAGE(true, false, 2),
        /** Cousins, wed by the cleric's dispensation (no cleric, no such wedding). */
        DISPENSATION(false, true, 1);

        private final boolean love;
        private final boolean noted;
        private final int drift;

        Kind(boolean love, boolean noted, int drift) {
            this.love = love;
            this.noted = noted;
            this.drift = drift;
        }

        /** Married for love (and so liable to sour), rather than for interest (and so liable to grow fond). */
        public boolean love() {
            return love;
        }

        /** Worth a line in the village's chronicle; plain weddings are only talked about. */
        public boolean noted() {
            return noted;
        }

        /** How much fondness this kind of marriage gains every {@link #DRIFT_DAYS}, besides the couple's own drift. */
        int drift() {
            return drift;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The chronicle key of a wedding of this kind between two of the village's people. */
        public String chronicleKey() {
            return "wedding_" + key();
        }
    }

    /** How a marriage fares on a day. */
    public enum Fate {
        HAPPY, CONTENT, UNHAPPY;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the village tells of a marriage that is no longer news, if anything worth telling. */
    public enum Tale {
        /** Married for interest, and they came to love each other. */
        GREW_FOND,
        /** Married for interest, and it stayed cold. */
        COLD,
        /** Married for love, and the love did not last. */
        SOURED,
        /** Ran off, and the family still has not forgiven them. */
        ESTRANGED,
        /** Ran off, and all is forgiven. */
        FORGIVEN,
        /** Widowed: the other is gone. */
        MOURNED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * A marriage as the village's people tell it: the two names, the kind, the tale (if any), whether it
     * is news, whether one of the two is a player, whether the couple is still away (they ran off and
     * have not come back) and, for a marriage between two villages, the other village's name.
     */
    public record Told(String first, String second, Kind kind, Optional<Tale> tale, boolean recent, boolean outsider,
                       boolean away, String abroad) {

        public Told {
            Objects.requireNonNull(first, "first");
            Objects.requireNonNull(second, "second");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(tale, "tale");
            Objects.requireNonNull(abroad, "abroad");
        }

        /** A marriage at home, the couple at home. */
        public Told(String first, String second, Kind kind, Optional<Tale> tale, boolean recent, boolean outsider) {
            this(first, second, kind, tale, recent, outsider, false, "");
        }

        /** As told while the couple is still away. */
        public Told awayNow() {
            return new Told(first, second, kind, tale, recent, outsider, true, abroad);
        }
    }

    public Wedding {
        Objects.requireNonNull(first, "first");
        Objects.requireNonNull(firstName, "firstName");
        Objects.requireNonNull(second, "second");
        Objects.requireNonNull(secondName, "secondName");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(abroad, "abroad");
        affection = Math.clamp(affection, -MOST, MOST);
    }

    /** A marriage at home (both of the village, or one of it and a player). */
    public Wedding(InhabitantId first, String firstName, InhabitantId second, String secondName, Kind kind, long day,
                   int affection, boolean outsider, long ended) {
        this(first, firstName, second, secondName, kind, day, affection, outsider, ended, "");
    }

    /** Whether it joined two villages (one of the two came from, or went to, {@link #abroad}). */
    public boolean between() {
        return !abroad.isEmpty();
    }

    /** The same marriage as the other village's register keeps it: {@code village} is the name it tells. */
    public Wedding abroadIn(String village) {
        return new Wedding(first, firstName, second, secondName, kind, day, affection, outsider, ended, village);
    }

    /** Whether it still lasts (neither spouse died or left). */
    public boolean lasting() {
        return ended < 0;
    }

    /** Whether {@code person} is one of the two. */
    public boolean of(InhabitantId person) {
        return first.equals(person) || second.equals(person);
    }

    /** The marriage, ended on {@code when}. */
    public Wedding endedOn(long when) {
        return new Wedding(first, firstName, second, secondName, kind, day, affection, outsider, when, abroad);
    }

    /**
     * How many days a couple that ran off ({@link Kind#ELOPEMENT}) stays away before coming back wed:
     * {@link #AWAY_LEAST_DAYS} to {@link #AWAY_MOST_DAYS}, drawn from who the two are.
     */
    public int awayDays() {
        long mixed = first.value().getLeastSignificantBits() * 0x9E3779B97F4A7C15L ^ second.value().getLeastSignificantBits()
                ^ (first.value().getMostSignificantBits() + second.value().getMostSignificantBits()) * 0xC2B2AE3D27D4EB4FL;
        mixed ^= mixed >>> 29;
        return AWAY_LEAST_DAYS + (int) Math.floorMod(mixed, (long) (AWAY_MOST_DAYS - AWAY_LEAST_DAYS + 1));
    }

    /** The day a couple that ran off on the wedding's day comes back. */
    public long backOn() {
        return day + awayDays();
    }

    /**
     * How fond of each other they are on {@code today}, −100 to 100: the wedding day's fondness, moved
     * every {@link #DRIFT_DAYS} by the kind's drift and the couple's own (some couples drift apart,
     * some together). It stops where it was when the marriage ended.
     */
    public int harmony(long today) {
        long until = lasting() ? today : Math.min(today, ended);
        long steps = Math.max(0, until - day) / DRIFT_DAYS;
        long moved = affection + steps * (kind.drift() + ownDrift());
        return Math.clamp(moved, -MOST, MOST);
    }

    /** How the marriage fares on {@code today}. */
    public Fate fate(long today) {
        int harmony = harmony(today);
        return harmony >= HAPPY_AT ? Fate.HAPPY : harmony < UNHAPPY_BELOW ? Fate.UNHAPPY : Fate.CONTENT;
    }

    /** Whether the wedding is still the talk of the village on {@code today}. */
    public boolean recent(long today) {
        return today - day <= RECENT_DAYS && today >= day;
    }

    /** What the village tells of it on {@code today}, past the news, if anything is worth telling. */
    public Optional<Tale> tale(long today) {
        if (!lasting()) {
            return Optional.of(Tale.MOURNED);
        }
        var fate = fate(today);
        if (kind == Kind.ELOPEMENT) {
            return Optional.of(today - day >= FORGIVEN_AFTER_DAYS && fate != Fate.UNHAPPY ? Tale.FORGIVEN : Tale.ESTRANGED);
        }
        if (!kind.love() && fate == Fate.HAPPY) {
            return Optional.of(Tale.GREW_FOND);
        }
        if (!kind.love() && fate == Fate.UNHAPPY) {
            return Optional.of(Tale.COLD);
        }
        if (kind.love() && fate == Fate.UNHAPPY) {
            return Optional.of(Tale.SOURED);
        }
        return Optional.empty();
    }

    /** As the village's people tell it on {@code today}. */
    public Told told(long today) {
        return new Told(firstName, secondName, kind, recent(today) ? Optional.empty() : tale(today), recent(today), outsider, false,
                abroad);
    }

    /** The couple's own drift, −3 to 3, drawn from who the two are (the same either way round). */
    int ownDrift() {
        var low = first.value().compareTo(second.value()) <= 0 ? first : second;
        var high = low == first ? second : first;
        long mixed = low.value().getMostSignificantBits() * 0xBF58476D1CE4E5B9L
                ^ high.value().getLeastSignificantBits() * 0x94D049BB133111EBL
                ^ low.value().getLeastSignificantBits() ^ high.value().getMostSignificantBits() * 0x9E3779B97F4A7C15L;
        mixed ^= mixed >>> 31;
        return (int) Math.floorMod(mixed, 7L) - 3;
    }
}
