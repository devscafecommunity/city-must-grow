package com.devscafe.citymustgrow.common.actor;

import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The places one of the people holds, as a vanilla villager holds them (the same points of interest,
 * so beds, workstations and bells are shared fairly with any villager still about): a bed, a
 * workstation that gives the trade, the bell where the village meets. Claimed when missing, let go
 * when the block is gone, and all let go when the person dies, leaves or takes up an office.
 */
final class Lodgings {

    /**
     * How far from where it stands one of the people looks for a bed, a workstation or a bell.
     * Must cover a village corner to corner: the decision {@code forma-das-vilas} measured a level
     * 6 capital's box up to 123x131 after the avenues (diagonal ~180); 48 (vanilla's own village
     * radius) left one on one side unable to ever reach a workshop on the other (reported by the
     * owner 2026-12-24: "o ferreiro nunca esta na sua oficina").
     */
    static final int REACH = 200;
    /** How often what is held is checked and what is missing looked for. */
    static final int LOOK_EVERY = 40;

    private Optional<BlockPos> home = Optional.empty();
    private Optional<BlockPos> job = Optional.empty();
    private Optional<BlockPos> meeting = Optional.empty();

    Optional<BlockPos> home() {
        return home;
    }

    Optional<BlockPos> job() {
        return job;
    }

    Optional<BlockPos> meeting() {
        return meeting;
    }

    /** Checks what is held and looks for what is missing, now and then. */
    void tick(Actor actor, ServerLevel level) {
        if ((level.getGameTime() + actor.getId()) % LOOK_EVERY != 0) {
            return;
        }
        var poi = level.getPoiManager();
        home = home.filter(pos -> poi.exists(pos, type -> type.is(PoiTypes.HOME)));
        meeting = meeting.filter(pos -> poi.exists(pos, type -> type.is(PoiTypes.MEETING)));
        var profession = actor.getVillagerData().profession();
        if (job.isPresent()) {
            var site = poi.getType(job.get());
            if (site.isEmpty()) {
                // The workstation is gone.
                job = Optional.empty();
                actor.lostWorkstation();
            } else if (!heldBy(profession).test(site.get())) {
                // Not its trade's (it was given another): let go of it.
                poi.release(job.get());
                job = Optional.empty();
            }
            profession = actor.getVillagerData().profession();
        }
        var at = actor.blockPosition();
        if (home.isEmpty()) {
            home = takeNearest(level, type -> type.is(PoiTypes.HOME), at);
        }
        if (meeting.isEmpty()) {
            meeting = takeNearest(level, type -> type.is(PoiTypes.MEETING), at);
        }
        if (job.isEmpty() && !actor.child() && !profession.is(VillagerProfession.NITWIT)) {
            if (profession.is(VillagerProfession.NONE)) {
                job = takeNearest(level, VillagerProfession.ALL_ACQUIRABLE_JOBS, at);
                var trade = job.flatMap(poi::getType).flatMap(Lodgings::professionOf);
                if (trade.isPresent()) {
                    actor.takeUpTrade(trade.get());
                } else {
                    job.ifPresent(poi::release);
                    job = Optional.empty();
                }
            } else {
                job = takeNearest(level, heldBy(profession), at);
            }
        }
    }

    /** Claims the nearest free point of interest of the kind (as villagers go for the nearest). */
    private static Optional<BlockPos> takeNearest(ServerLevel level, Predicate<Holder<PoiType>> kind, BlockPos at) {
        var poi = level.getPoiManager();
        return poi.findClosest(kind, at, REACH, PoiManager.Occupancy.HAS_SPACE)
                .flatMap(nearest -> poi.take(kind, (type, pos) -> pos.equals(nearest), nearest, 1));
    }

    /** Takes over what a villager held (its claims stay as they are: nothing is let go and claimed again). */
    void adopt(Optional<BlockPos> home, Optional<BlockPos> job, Optional<BlockPos> meeting) {
        this.home = home;
        this.job = job;
        this.meeting = meeting;
    }

    /** Lets go of everything: the bed, the workstation and the bell are free for others. */
    void release(ServerLevel level) {
        var poi = level.getPoiManager();
        // Only what is still a point of interest: one gone, or never claimed, has no ticket to give back.
        java.util.stream.Stream.of(home, job, meeting).flatMap(Optional::stream)
                .filter(pos -> poi.getType(pos).isPresent())
                .forEach(poi::release);
        home = Optional.empty();
        job = Optional.empty();
        meeting = Optional.empty();
    }

    void save(ValueOutput output) {
        home.ifPresent(pos -> output.store("home", BlockPos.CODEC, pos));
        job.ifPresent(pos -> output.store("job_site", BlockPos.CODEC, pos));
        meeting.ifPresent(pos -> output.store("meeting_point", BlockPos.CODEC, pos));
    }

    void load(ValueInput input) {
        home = input.read("home", BlockPos.CODEC);
        job = input.read("job_site", BlockPos.CODEC);
        meeting = input.read("meeting_point", BlockPos.CODEC);
    }

    private static Predicate<Holder<PoiType>> heldBy(Holder<VillagerProfession> profession) {
        return profession.value().heldJobSite();
    }

    /** The trade a workstation gives (the one whose workstation it is; never "none", which takes any). */
    static Optional<Holder<VillagerProfession>> professionOf(Holder<PoiType> site) {
        return BuiltInRegistries.VILLAGER_PROFESSION.listElements()
                .filter(profession -> !profession.is(VillagerProfession.NONE) && !profession.is(VillagerProfession.NITWIT))
                .filter(profession -> profession.value().heldJobSite().test(site))
                .map(profession -> (Holder<VillagerProfession>) profession)
                .findFirst();
    }
}
