package com.devscafe.citymustgrow.core.tavern;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Whether a player may hire a band or take on a companion now (decision tavernas-e-mercenarios §5,
 * §6): the checks in order, the first that fails is the answer. A band hired this week is gone from
 * the tavern for everyone; a companion is one in the world, so one another player has is refused,
 * and one the player has already is not taken twice.
 */
public final class Hiring {

    /** The answer, and why not. */
    public enum Verdict {
        OK,
        /** The band was hired by someone already this week, or is not in this tavern. */
        GONE,
        /** The companion follows another player. */
        TAKEN,
        /** The companion follows this player already. */
        WITH_YOU,
        /** The player's main level is below what the companion asks. */
        LEVEL,
        /** The retinue has no room for them. */
        FULL,
        /** The companion will not ride with someone who follows the player. */
        DISLIKES,
        /** The player has not the emeralds. */
        PURSE
    }

    /** What a band's hire is decided on. */
    public record BandAsk(boolean present, int count, int roomLeft, int price, long purse) {
    }

    /**
     * What a companion's hire is decided on.
     *
     * @param owner     who has the companion now, if anyone
     * @param player    who asks
     * @param retinue   the player's retinue
     * @param cap       how many their retinue may hold
     * @param mainLevel their main level
     * @param purse     their emeralds
     */
    public record CompanionAsk(Companion companion, Optional<UUID> owner, UUID player, Retinue retinue, int cap,
                               int mainLevel, long purse) {
    }

    private record Check<T>(Verdict verdict, Predicate<T> fails) {
    }

    private static final List<Check<BandAsk>> BAND = List.of(
            new Check<>(Verdict.GONE, ask -> !ask.present()),
            new Check<>(Verdict.FULL, ask -> ask.count() > ask.roomLeft()),
            new Check<>(Verdict.PURSE, ask -> ask.price() > ask.purse()));

    private static final List<Check<CompanionAsk>> COMPANION = List.of(
            new Check<>(Verdict.WITH_YOU, ask -> ask.owner().filter(ask.player()::equals).isPresent()
                    || ask.retinue().has(ask.companion().id())),
            new Check<>(Verdict.TAKEN, ask -> ask.owner().isPresent()),
            new Check<>(Verdict.LEVEL, ask -> ask.mainLevel() < ask.companion().minLevel()),
            new Check<>(Verdict.FULL, ask -> ask.retinue().size() >= ask.cap()),
            new Check<>(Verdict.DISLIKES, ask -> ask.companion().dislikes().stream().anyMatch(ask.retinue()::has)),
            new Check<>(Verdict.PURSE, ask -> ask.companion().price() > ask.purse()));

    private Hiring() {
    }

    public static Verdict band(BandAsk ask) {
        return first(BAND, ask);
    }

    public static Verdict companion(CompanionAsk ask) {
        return first(COMPANION, ask);
    }

    private static <T> Verdict first(List<Check<T>> checks, T ask) {
        return checks.stream().filter(check -> check.fails().test(ask)).map(Check::verdict).findFirst().orElse(Verdict.OK);
    }
}
