package com.devscafe.citymustgrow.core.colony;

import java.util.OptionalLong;

/**
 * Whether a village may start looking for a site (R2.24) and, if not, the first reason why. The
 * checks run in the order of the enum, cheapest and most final first.
 */
public final class Eligibility {

    /** The answer: {@link #GO}, or what stands in the way. */
    public enum Verdict {
        GO,
        DISABLED,
        NO_LINEAGE,
        CONTACTED,
        PROCESS_ACTIVE,
        LINEAGE_FULL,
        REGION_FULL,
        TOO_MANY_COLONIES,
        WORLD_FULL,
        FOUNDING_COOLDOWN,
        COOLDOWN,
        TOO_FEW_VILLAGERS,
        TOO_LITTLE_FOOD,
        TOO_LITTLE_KIT,
        NO_CARTOGRAPHER
    }

    /**
     * What is known of the village today.
     *
     * @param lineage          its lineage, if it has one
     * @param contacted        its line has met another village
     * @param processActive    it already searches, or holds a proposal
     * @param lineageVillages  villages its line has
     * @param regionVillages   villages of lines in its region
     * @param colonies         colonies it already founded
     * @param population       its villagers
     * @param foodDays         days of food it has
     * @param kitReady         the stock holds the materials of the expedition's kit
     * @param cartographerLevel level of its cartographer, 0 if none
     * @param lastSearch       day of its last search, if any
     * @param day              today
     */
    public record Facts(java.util.Optional<Lineage> lineage, boolean contacted, boolean processActive,
                        long lineageVillages, long regionVillages, long colonies, int population, long foodDays,
                        boolean kitReady, int cartographerLevel, OptionalLong lastSearch, long day,
                        long worldColonies, OptionalLong lastFounding) {

        /** With no world cap reached and no recent founding. */
        public Facts(java.util.Optional<Lineage> lineage, boolean contacted, boolean processActive,
                     long lineageVillages, long regionVillages, long colonies, int population, long foodDays,
                     boolean kitReady, int cartographerLevel, OptionalLong lastSearch, long day) {
            this(lineage, contacted, processActive, lineageVillages, regionVillages, colonies, population, foodDays,
                    kitReady, cartographerLevel, lastSearch, day, 0, OptionalLong.empty());
        }

        /** With the kit in stock. */
        public Facts(java.util.Optional<Lineage> lineage, boolean contacted, boolean processActive,
                     long lineageVillages, long regionVillages, long colonies, int population, long foodDays,
                     int cartographerLevel, OptionalLong lastSearch, long day) {
            this(lineage, contacted, processActive, lineageVillages, regionVillages, colonies, population, foodDays,
                    true, cartographerLevel, lastSearch, day);
        }
    }

    private Eligibility() {
    }

    public static Verdict of(ColonySettings settings, Facts facts) {
        if (!settings.enabled()) {
            return Verdict.DISABLED;
        }
        if (facts.lineage().isEmpty()) {
            return Verdict.NO_LINEAGE;
        }
        if (facts.contacted()) {
            return Verdict.CONTACTED;
        }
        if (facts.processActive()) {
            return Verdict.PROCESS_ACTIVE;
        }
        if (facts.lineageVillages() >= settings.lineageBudget()) {
            return Verdict.LINEAGE_FULL;
        }
        if (facts.regionVillages() >= settings.regionBudget()) {
            return Verdict.REGION_FULL;
        }
        if (facts.colonies() >= settings.maxChildren()) {
            return Verdict.TOO_MANY_COLONIES;
        }
        if (facts.worldColonies() >= settings.pace().maxColonies()) {
            return Verdict.WORLD_FULL;
        }
        var needs = settings.requirements(facts.lineage().get().generation());
        if (facts.lastSearch().isPresent() && facts.day() - facts.lastSearch().getAsLong() < needs.cooldownDays()) {
            return Verdict.COOLDOWN;
        }
        if (facts.lastFounding().isPresent()
                && facts.day() - facts.lastFounding().getAsLong() < settings.pace().foundingCooldownDays()) {
            return Verdict.FOUNDING_COOLDOWN;
        }
        if (facts.population() < needs.population() || facts.population() - settings.people() < settings.originMinimum()) {
            return Verdict.TOO_FEW_VILLAGERS;
        }
        if (facts.foodDays() < needs.foodDays()) {
            return Verdict.TOO_LITTLE_FOOD;
        }
        if (!facts.kitReady()) {
            return Verdict.TOO_LITTLE_KIT;
        }
        if (facts.cartographerLevel() < needs.cartographerLevel()) {
            return Verdict.NO_CARTOGRAPHER;
        }
        return Verdict.GO;
    }
}
