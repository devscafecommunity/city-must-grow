package com.devscafe.citymustgrow.core.social;

import com.devscafe.citymustgrow.core.social.Line.Kind;
import com.devscafe.citymustgrow.core.social.Line.Part;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.List;
import java.util.Optional;

/**
 * The village's life the player only passes by (decision conversas-e-relacoes): a greeting from
 * someone they walk past, and a few words overheard between two of its people.
 */
public final class Ambient {

    /** The parts of the day a greeting knows. */
    public enum Time {
        MORNING, DAY, EVENING, NIGHT;

        /** The part of the day at {@code dayTime} (ticks into the day, 0 at sunrise). */
        public static Time of(long dayTime) {
            long tick = Math.floorMod(dayTime, 24_000L);
            if (tick < 5_000) {
                return MORNING;
            }
            if (tick < 11_000) {
                return DAY;
            }
            return tick < 13_500 ? EVENING : NIGHT;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** A person greets the same player at most this often (ticks): half a day. */
    public static final long GREET_TICKS = 12_000;
    /** A player overhears a conversation at most this often (ticks). */
    public static final long OVERHEAR_TICKS = 1_200;

    static final String GREET = "citymustgrow.greet.";
    static final String GOSSIP = "citymustgrow.gossip.";

    private Ambient() {
    }

    /** What {@code person}, standing so with the player ({@code band}), says passing them by at {@code time}. */
    public static Line greeting(InhabitantId person, Band band, Time time, String player, long day) {
        var random = Conversation.draw(person, day, 101);
        return switch (band) {
            case HOSTILE -> Line.of(GREET + "hostile." + random.nextInt(2));
            case WARY -> Line.of(GREET + "wary." + random.nextInt(2));
            case NEUTRAL, FRIENDLY -> Line.of(GREET + "neutral." + time.key());
            case FRIEND, CONFIDANT -> Line.of(GREET + "friend." + time.key(), Part.text(player));
        };
    }

    /**
     * What a player overhears {@code speaker} say to {@code listener} on {@code day}: the village's
     * latest news, what the speaker thinks of the player ({@code band}), or small talk.
     */
    public static Line overheard(InhabitantId speaker, String speakerName, String listenerName, Band band, String player,
                                 List<Chronicle.Entry> news, long day) {
        var random = Conversation.draw(speaker, day, 202);
        var who = Part.text(speakerName);
        var to = Part.text(listenerName);
        Optional<Chronicle.Entry> latest = news.stream().filter(entry -> day - entry.day() <= Conversation.NEWS_DAYS)
                .reduce((first, second) -> second);
        int pick = random.nextInt(3);
        if (pick == 0 && latest.isPresent()) {
            return Line.of(GOSSIP + "news", who, to, new Part(Kind.CHRONICLE, latest.get().key(), latest.get().amount()));
        }
        if (pick == 1 && band.atLeast(Band.FRIEND)) {
            return Line.of(GOSSIP + "player.good", who, to, Part.text(player));
        }
        if (pick == 1 && !band.atLeast(Band.NEUTRAL)) {
            return Line.of(GOSSIP + "player.bad", who, to, Part.text(player));
        }
        return Line.of(GOSSIP + "small." + random.nextInt(4), who, to);
    }
}
