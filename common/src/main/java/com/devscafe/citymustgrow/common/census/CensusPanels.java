package com.devscafe.citymustgrow.common.census;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.CensusPanel;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;

/**
 * The census panel of a village ({@link CensusPanel}): its living people, each as the census knows
 * them and, where their body is loaded, as they are now (job, activity, bed, health); and how many
 * job sites its land has against villagers with a job.
 */
public final class CensusPanels {

    /** Food enough for longer than this shows as this. */
    static final int MOST_DAYS = 99;

    private CensusPanels() {
    }

    public static CensusPanel of(ServerLevel level, Village village, double foodDays, MarketOffer.Anchor anchor) {
        long day = village.day();
        var people = village.census().livingPeople().stream()
                .sorted(Comparator.comparing(Inhabitant::fullName).thenComparing(person -> person.id().toString()))
                .map(person -> person(level, person, day))
                .toList();
        var center = village.site().center();
        var centerPos = new BlockPos(center.x(), center.y(), center.z());
        int jobSites = (int) level.getPoiManager().findAll(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), pos -> true,
                centerPos, LevelCensus.RADIUS, PoiManager.Occupancy.ANY).count();
        int employed = (int) people.stream().filter(person -> person.loaded() && !person.serving() && !person.job().isEmpty()).count();
        return new CensusPanel(village.name(), village.homes(), (int) Math.min(MOST_DAYS, Math.floor(foodDays)), jobSites,
                employed, people, anchor);
    }

    private static CensusPanel.Person person(ServerLevel level, Inhabitant person, long day) {
        Optional<Entity> body = person.body().map(level::getEntity).filter(Entity::isAlive);
        if (body.isPresent() && body.get() instanceof Villager villager) {
            String job = villager.getVillagerData().profession().unwrapKey()
                    .filter(key -> !key.equals(VillagerProfession.NONE))
                    .map(key -> key.identifier().toString()).orElse("");
            String activity = villager.getBrain().getActiveNonCoreActivity().map(Activity::getName).orElse("idle");
            return new CensusPanel.Person(villager.getId(), person.fullName(), job, false,
                    job.isEmpty() ? 0 : villager.getVillagerData().level(), villager.isBaby(), activity,
                    villager.getBrain().getMemory(MemoryModuleType.HOME).isPresent(), health(villager));
        }
        if (body.isPresent() && body.get() instanceof Actor actor) {
            return new CensusPanel.Person(actor.getId(), person.fullName(), actor.persona().map(Object::toString).orElse(""),
                    true, 0, false, "serve", actor.hasHome(), health(actor));
        }
        String job = person.office().or(person::trade).map(Object::toString).orElse("");
        return new CensusPanel.Person(-1, person.fullName(), job, person.serving(), 0, !person.adult(day), "", false, 100);
    }

    private static int health(LivingEntity body) {
        return Math.round(100 * body.getHealth() / Math.max(1, body.getMaxHealth()));
    }
}
