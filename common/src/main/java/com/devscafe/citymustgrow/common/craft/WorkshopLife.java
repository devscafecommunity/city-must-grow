package com.devscafe.citymustgrow.common.craft;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.core.app.GeneratedPlaces;
import com.devscafe.citymustgrow.core.building.Grades;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.Workshop;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/**
 * The craftsmen at work in the village's workshops ({@link Workshop}): a villager whose job site
 * is a workstation of a workshop is its craftsman. In working hours it goes between its
 * workstation and the places of the yard its trade works at (the anvil, the targets, the stacks:
 * {@link Anchor.Kind#WORK_SPOT}), and where it gets to one it works: it swings its arm, and its
 * trade's work sound is heard. A craftsman that worked at its workshop today is one of the day's
 * craftsmen of its trade, and only they make the workshop's goods
 * ({@link com.devscafe.citymustgrow.core.craft.Chain#workshop}): a workshop nobody works at makes
 * nothing, and one of a higher grade (a workstation more) has a craftsman more.
 *
 * <p>Seen every few seconds; what it saw of a village is kept until the day after.
 */
public final class WorkshopLife {

    /** A vanilla villager's working hours, in ticks of the day. */
    static final int WORK_FROM = 2_000;
    static final int WORK_UNTIL = 9_000;
    /** This close to a workstation or a work spot, a craftsman is at work there. */
    static final double AT_WORK = 2.0;
    /** One chance in this many, each time it is seen, that a craftsman goes to another place of its workshop. */
    static final int MOVE_CHANCE = 3;
    private static final float WALK_SPEED = 0.5f;
    /** Craftsmen are looked for this far round a workshop's lot. */
    private static final int AROUND = 16;
    private static final long DAY = 24_000;

    /** A workshop as it stands: its lot, the trade's family, its workstations and its work spots. */
    record Standing(Lot lot, Workshop kind, List<BlockPos> stations, List<BlockPos> spots) {
    }

    private record Worked(VillageId village, UUID craftsman) implements Comparable<Worked> {

        @Override
        public int compareTo(Worked other) {
            int byVillage = village.compareTo(other.village);
            return byVillage != 0 ? byVillage : craftsman.compareTo(other.craftsman);
        }
    }

    private final ServerLevel level;
    /** The day each craftsman last worked, and at what trade. */
    private final TreeMap<Worked, Long> days = new TreeMap<>();
    private final TreeMap<Worked, ResourceId> trades = new TreeMap<>();

    public WorkshopLife(ServerLevel level) {
        this.level = level;
    }

    /** The village's workshops that stand and were built by the village (it knows their places). */
    List<Standing> workshops(Village village) {
        var underway = village.underway();
        var standing = new ArrayList<Standing>();
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).of(village.id());
        for (var lot : village.plan().lots()) {
            var family = Grades.family(lot.building());
            var kind = Workshop.ofType(family.path());
            if (kind.isEmpty() || !family.namespace().equals("citymustgrow") || underway.filter(lot::equals).isPresent()) {
                continue;
            }
            works.stream().filter(work -> work.lot().equals(lot)).findFirst().ifPresent(work -> standing.add(new Standing(lot,
                    kind.get(), places(lot, work.blueprint(), work.rotation(), Anchor.Kind.WORKSTATION),
                    places(lot, work.blueprint(), work.rotation(), Anchor.Kind.WORK_SPOT))));
        }
        return standing;
    }

    private static List<BlockPos> places(Lot lot, ResourceId blueprint, int rotation, Anchor.Kind kind) {
        return GeneratedPlaces.of(lot, blueprint, rotation, kind).stream().map(GeneratedPlaces.Place::at)
                .map(WorkshopLife::pos).toList();
    }

    private static BlockPos pos(Position at) {
        return new BlockPos(at.x(), at.y(), at.z());
    }

    /**
     * Sees the village's craftsmen: those at work are counted for today, and some go to another
     * place of their workshop. Returns how many of each trade worked at the village's workshops today.
     */
    public TreeMap<ResourceId, Integer> step(Village village) {
        long now = level.getDayTime();
        long today = now / DAY;
        long hour = now % DAY;
        boolean working = hour >= WORK_FROM && hour < WORK_UNTIL;
        var random = level.getRandom();
        for (var workshop : workshops(village)) {
            if (workshop.stations().isEmpty() || !level.isLoaded(workshop.stations().getFirst())) {
                continue;
            }
            var lot = workshop.lot();
            var area = new AABB(lot.origin().x() - AROUND, lot.origin().y() - AROUND, lot.origin().z() - AROUND,
                    lot.maxX() + AROUND + 1, lot.origin().y() + AROUND, lot.maxZ() + AROUND + 1);
            for (var villager : level.getEntitiesOfClass(Villager.class, area, villager -> craftsmanOf(villager, workshop))) {
                var trade = villager.getVillagerData().profession().unwrapKey()
                        .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()));
                if (trade.isEmpty() || !working || villager.isSleeping() || villager.isBaby()) {
                    continue;
                }
                var places = new ArrayList<>(workshop.spots());
                places.addAll(workshop.stations());
                var at = places.stream().filter(place -> villager.position().closerThan(place.getBottomCenter(), AT_WORK)).findFirst();
                if (at.isPresent()) {
                    var key = new Worked(village.id(), villager.getUUID());
                    days.put(key, today);
                    trades.put(key, trade.get());
                    work(villager, at.get());
                }
                if (random.nextInt(MOVE_CHANCE) == 0) {
                    var next = places.get(random.nextInt(places.size()));
                    villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(next, WALK_SPEED, 1));
                }
            }
        }
        days.entrySet().removeIf(entry -> entry.getValue() < today - 1);
        trades.keySet().retainAll(days.keySet());
        var counted = new TreeMap<ResourceId, Integer>();
        days.forEach((key, day) -> {
            if (key.village().equals(village.id()) && day == today) {
                counted.merge(trades.get(key), 1, Integer::sum);
            }
        });
        return counted;
    }

    /** Whether the villager's job site is one of the workshop's workstations. */
    private boolean craftsmanOf(Villager villager, Standing workshop) {
        return villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                .filter(site -> site.dimension().equals(level.dimension()))
                .map(site -> workshop.stations().contains(site.pos()))
                .orElse(false);
    }

    /** The craftsman works where it stands: it looks at it, swings its arm, and its trade's work is heard. */
    private void work(Villager villager, BlockPos at) {
        villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(at));
        villager.swing(InteractionHand.MAIN_HAND);
        var sound = villager.getVillagerData().profession().value().workSound();
        if (sound != null) {
            level.playSound(null, at, sound, SoundSource.NEUTRAL, 0.6f, 1.0f);
        }
    }

    /** Forgets what it saw of a village that is gone. */
    public void forget(VillageId village) {
        days.keySet().removeIf(key -> key.village().equals(village));
        trades.keySet().retainAll(days.keySet());
    }
}
