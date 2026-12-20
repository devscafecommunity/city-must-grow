package com.devscafe.citymustgrow.core.bandit;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.power.Disadvantage;
import com.devscafe.citymustgrow.core.power.Strength;
import java.util.List;
import java.util.Optional;

/**
 * Whether a traveller meets bandits at this check (decision bandidos-e-desvantagem §3): first the
 * rules that spare them ({@link Spared}, the first that applies answers), then the chance, made of a
 * base and its factors: weakness (the disadvantage of a typical band against their party), night, a
 * hideout near, the wilds and the lure of what they carry. Never constant: a cooldown after every
 * encounter and a daily budget. The roll is keyed by the world, the player and the check.
 */
public final class EncounterOdds {

    /** Ticks between two checks: thirty seconds. */
    public static final long CHECK_EVERY = 600;
    /** The band the weakness is measured against: three looters. */
    public static final Strength TYPICAL_BAND = Strength.of(List.of(BanditKind.LOOTER.fighter(), BanditKind.LOOTER.fighter(),
            BanditKind.LOOTER.fighter()));
    static final double WEAKEST = 2.0;
    static final double STRONGEST = 0.15;
    static final double NIGHT = 1.5;
    static final double WILDS = 1.25;
    /** Farther than this from every village is the wilds. */
    static final double WILDS_FROM = 256;
    /** A hideout at the doorstep triples the odds. */
    static final double HUT_PULL = 2;

    /** One rule that spares a traveller. */
    @FunctionalInterface
    interface Rule {
        boolean spares(Traveller traveller, Ledger ledger, BanditSettings settings);
    }

    /** Why a traveller is spared, in the order the rules are asked. */
    public enum Spared {
        OFF((traveller, ledger, settings) -> !settings.enabled()),
        NOT_PREY((traveller, ledger, settings) -> !traveller.prey()),
        NEW_PLAYER((traveller, ledger, settings) -> traveller.playedDays() < settings.graceDays()),
        VILLAGE_LAND((traveller, ledger, settings) -> traveller.onVillageLand()),
        COOLDOWN((traveller, ledger, settings) -> ledger.since(traveller.tick()) < settings.cooldownTicks()),
        BUDGET((traveller, ledger, settings) -> ledger.on(traveller.day()) >= settings.mostPerDay()),
        BAND_OUT((traveller, ledger, settings) -> traveller.bandOut());

        private final Rule rule;

        Spared(Rule rule) {
            this.rule = rule;
        }
    }

    /** The odds at one check: spared (and why), or the chance. */
    public record Odds(Optional<Spared> spared, double chance) {

        public static Odds spared(Spared why) {
            return new Odds(Optional.of(why), 0);
        }
    }

    private EncounterOdds() {
    }

    /** The odds of {@code traveller}, whose encounters so far are {@code ledger}, under {@code settings}. */
    public static Odds of(Traveller traveller, Ledger ledger, BanditSettings settings) {
        for (var why : Spared.values()) {
            if (why.rule.spares(traveller, ledger, settings)) {
                return Odds.spared(why);
            }
        }
        double chance = settings.basePermille() / 1000.0 * weakness(traveller.party()) * (traveller.night() ? NIGHT : 1)
                * hut(traveller, settings) * wilds(traveller) * (1 + traveller.valuables().temptation() / 2);
        return new Odds(Optional.empty(), Math.min(settings.maxChancePermille() / 1000.0, chance));
    }

    /** {@code 2^-d}, d the typical band's disadvantage against the party, between 0.15 and 2. */
    public static double weakness(Strength party) {
        return Math.clamp(Math.pow(2, -Disadvantage.of(TYPICAL_BAND, party)), STRONGEST, WEAKEST);
    }

    private static double hut(Traveller traveller, BanditSettings settings) {
        var distance = traveller.hutDistance();
        if (distance.isEmpty() || distance.getAsDouble() >= settings.hutRadius()) {
            return 1;
        }
        return 1 + HUT_PULL * (1 - distance.getAsDouble() / settings.hutRadius());
    }

    private static double wilds(Traveller traveller) {
        var distance = traveller.villageDistance();
        return distance.isEmpty() || distance.getAsDouble() > WILDS_FROM ? WILDS : 1;
    }

    /** Whether the check at {@code tick} of {@code player} in the world of {@code seed} meets a band. */
    public static boolean roll(Odds odds, long seed, long player, long tick) {
        return odds.spared().isEmpty()
                && SimRandom.seeded(seed).fork(player).fork(Math.floorDiv(tick, CHECK_EVERY)).chance(odds.chance());
    }
}
