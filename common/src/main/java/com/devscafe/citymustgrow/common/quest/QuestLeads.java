package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.bandit.BanditSavedData;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.common.chronicle.ChronicleSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.tavern.TavernPlaces;
import com.devscafe.citymustgrow.core.bandit.HutSites;
import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.quest.Lead;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * What the world round a village holds that errands are born of (decision missoes §11), read for
 * the board: each reader a row of {@link #READERS}, so a new kind of lead is one more line.
 * Bandits' leads only where bandits roam ({@code bandits} switch) and in the overworld.
 */
public final class QuestLeads {

    /** A hideout this near a village threatens it (the raids reach less far, the roads' bands farther). */
    static final int HIDEOUT_WITHIN = 400;
    /** No hut is raised this near a village (bandits' own rule): such a site is never a lead. */
    static final int HIDEOUT_NOT_WITHIN = 160;
    /** The days of the watch's ledger a hunt reads: today and the two before. */
    static final int SIGHTED_DAYS = 3;
    /** A neighbour this far off at most gets a letter. */
    static final int NEIGHBOUR_WITHIN = 1200;

    private static final long CLOCK_DAY = 24_000L;

    private static final List<BiFunction<ServerLevel, Village, List<Lead>>> READERS = List.of(
            QuestLeads::hideouts, QuestLeads::raided, QuestLeads::sighted, QuestLeads::hunger, QuestLeads::neighbours,
            QuestLeads::tavern);

    private QuestLeads() {
    }

    /** Every lead round {@code village}, in the order of the readers. */
    public static List<Lead> of(ServerLevel level, Village village) {
        var leads = new ArrayList<Lead>();
        READERS.forEach(reader -> leads.addAll(reader.apply(level, village)));
        return leads;
    }

    /** The village's center as the core reads it. */
    static Position center(Village village) {
        var center = village.site().center();
        return new Position(center.x(), center.y(), center.z());
    }

    private static boolean banditsRoam(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD && CityMustGrow.running().map(mod -> mod.bandits().on(level)).orElse(false);
    }

    /** The hideouts' sites near it, nearest first, none cleared or found unfit for a hut. */
    static List<Lead> hideouts(ServerLevel level, Village village) {
        if (!banditsRoam(level)) {
            return List.of();
        }
        var center = center(village);
        var data = Bandits.data(level);
        return HutSites.near(level.getSeed(), center.x(), center.z(), HIDEOUT_WITHIN).stream()
                .filter(site -> site.distanceTo(center.x(), center.z()) >= HIDEOUT_NOT_WITHIN)
                .filter(site -> data.hut(site.key()).map(hut -> hut.state() == BanditSavedData.HutState.STANDING).orElse(true))
                .<Lead>map(site -> new Lead.Hideout(new Position(site.x(), center.y(), site.z()),
                        (int) Math.round(site.distanceTo(center.x(), center.z()))))
                .toList();
    }

    /** The night bandits last raided it, if they ever did. */
    static List<Lead> raided(ServerLevel level, Village village) {
        if (!banditsRoam(level)) {
            return List.of();
        }
        // Raids are dated by the clock's days, missions by the world's ticks: the raid is told as so many days ago.
        long clockToday = level.getServer().overworld().getDayTime() / CLOCK_DAY;
        long today = Quests.today(level);
        return Bandits.data(level).lastRaid(village.id().value().toString())
                .<Lead>map(day -> new Lead.Raided(today - Math.max(0, clockToday - day))).stream().toList();
    }

    /** The foes its watch saw in its last days. */
    static List<Lead> sighted(ServerLevel level, Village village) {
        long since = village.day() - SIGHTED_DAYS + 1;
        long foes = ChronicleSavedData.of(level).days(village.id()).stream().filter(day -> day.day() >= since)
                .mapToLong(DayLedger::foeCount).sum();
        return foes > 0 ? List.of(new Lead.Sighted(foes)) : List.of();
    }

    /** How many days running it has been short of food. */
    static List<Lead> hunger(ServerLevel level, Village village) {
        int days = village.life().hungerDays();
        return days > 0 ? List.of(new Lead.Hunger(days)) : List.of();
    }

    /** The nearest other village of the level, if near enough. */
    static List<Lead> neighbours(ServerLevel level, Village village) {
        var center = center(village);
        Optional<Village> nearest = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .filter(other -> !other.id().equals(village.id()))
                .filter(other -> distance(center, center(other)) <= NEIGHBOUR_WITHIN)
                .min(Comparator.comparingInt((Village other) -> distance(center, center(other))).thenComparing(Village::name));
        return nearest.<Lead>map(other -> new Lead.Neighbour(other.name(), center(other), distance(center, center(other)))).stream()
                .toList();
    }

    /** Its tavern, if one stands built. */
    static List<Lead> tavern(ServerLevel level, Village village) {
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(TavernPlaces.TAVERN) && !village.isUnderway(lot))
                .findFirst()
                .<Lead>map(lot -> new Lead.Tavern(new Position(lot.origin().x() + lot.width() / 2, lot.origin().y(),
                        lot.origin().z() + lot.depth() / 2)))
                .stream().toList();
    }

    private static int distance(Position from, Position to) {
        return (int) Math.round(Math.sqrt(from.horizontalDistanceSquared(to)));
    }
}
