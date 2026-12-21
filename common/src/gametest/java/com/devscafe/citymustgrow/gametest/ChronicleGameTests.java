package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.census.LevelCensus;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.common.chronicle.ChronicleSavedData;
import com.devscafe.citymustgrow.common.chronicle.DayWitness;
import com.devscafe.citymustgrow.common.info.VillageInfo;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.chronicle.Fallen;
import com.devscafe.citymustgrow.core.chronicle.Sky;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.ChroniclePage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;

/**
 * Decision {@code lore-e-cronicas.md}: the chronicle tells each day in prose, from what the village
 * saw that day: the sky, the foes, and who of its people fell, by name and how.
 */
final class ChronicleGameTests {

    private static final int PLOT_RADIUS = 7;

    private ChronicleGameTests() {
    }

    /**
     * A guard killed by a zombie and a villager killed by a fall are written in the village's day by
     * the death hook (the loader's own event), by name and how they died; the foes its watch saw are
     * written too. The book's page of that day names them, guards first, and does not count them again
     * as deaths no one saw.
     */
    static void aDayOfDeathsIsToldWithTheNamesOfThoseWhoFellAndHow(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Cronica", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var census = new LevelCensus(level, villages(helper), PLOT_RADIUS);
        var bodies = new ArrayList<Actor>();
        for (int i = 0; i < 3; i++) {
            bodies.add(villager(helper, new BlockPos(5 + i, 1, 4)));
        }
        var zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 1, 7));
        var skeleton = helper.spawn(EntityType.SKELETON, new BlockPos(12, 1, 7));
        var problems = new ArrayList<String>();
        try {
            census.reconcile(village);
            var recruit = Offices.recruits(level, village).getFirst();
            var persona = new Persona(ResourceId.parse("citymustgrow:guard"), "x", 0,
                    new EnumMap<EquipmentSlot, net.minecraft.world.item.Item>(EquipmentSlot.class), 1f, 30, 2, true,
                    Optional.empty());
            var guard = Offices.enlist(level, village, recruit, persona);
            census.reconcile(village);
            var guardName = village.census().byBody(guard.getUUID()).orElseThrow().fullName();
            var villager = bodies.stream().filter(body -> body != guard).findFirst().orElseThrow();
            var villagerName = village.census().byBody(villager.getUUID()).orElseThrow().fullName();

            DayWitness.sighted(level, village, List.of(zombie, skeleton), 1);
            guard.hurtServer(level, level.damageSources().mobAttack(zombie), 10_000);
            villager.hurtServer(level, level.damageSources().fall(), 10_000);
            census.reconcile(village);

            var day = ChronicleSavedData.of(level).days(village.id()).stream()
                    .filter(kept -> kept.day() == village.day()).findFirst().orElse(DayLedger.of(-1));
            if (!day.fallen().equals(List.of(new Fallen(guardName, true, "minecraft:zombie"),
                    new Fallen(villagerName, false, Fallen.FALL)))) {
                problems.add("the day keeps the guard killed by a zombie and the villager killed by a fall, got " + day.fallen());
            }
            if (day.foes().getOrDefault("minecraft:zombie", 0L) != 1 || day.foes().getOrDefault("minecraft:skeleton", 0L) != 1
                    || day.repelled() != 1) {
                problems.add("the day keeps the foes seen and those struck down, got " + day.foes() + " / " + day.repelled());
            }
            var book = VillageInfo.book(dimension(helper), village, level.getGameTime());
            var page = book.days().isEmpty() ? new ChroniclePage(-1, -1, "", List.of()) : book.days().getLast();
            var beats = page.phrases().stream().map(phrase -> phrase.key().replaceAll("^citymustgrow\\.day\\.|\\.\\d+$", "")).toList();
            if (page.from() != village.day() || !beats.contains("fallen.guard.one") || !beats.contains("fallen.villager.one")
                    || beats.indexOf("fallen.guard.one") > beats.indexOf("fallen.villager.one")
                    || beats.stream().anyMatch(beat -> beat.startsWith("died."))
                    || beats.stream().noneMatch(beat -> beat.startsWith("attack."))) {
                problems.add("the book's page of the day tells the attack and names the fallen, guards first, none unseen, got "
                        + page.from() + " " + beats);
            }
            var named = page.phrases().stream().flatMap(phrase -> phrase.args().stream())
                    .filter(arg -> arg.kind() == ChroniclePage.Arg.Kind.NAMES).flatMap(arg -> arg.words().stream()).toList();
            if (!named.equals(List.of(guardName, villagerName))) {
                problems.add("the page names " + guardName + " and " + villagerName + ", got " + named);
            }
        } finally {
            bodies.forEach(Actor::discard);
            zombie.discard();
            skeleton.discard();
            villages(helper).remove(village.id());
        }
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.succeed();
    }

    /**
     * A village in sight is looked at: its day keeps the sky over it and how it fares. One that loses
     * its last people tells its last page in the voice of an abandoned place.
     */
    static void aVillageLookedAtKeepsItsSkyAndAnEmptiedOneTellsItsLastPage(GameTestHelper helper) {
        var level = helper.getLevel();
        var dimension = dimension(helper);
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Ermo", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var problems = new ArrayList<String>();
        try {
            village.growPopulation(4);
            DayWitness.look(dimension);
            var sky = level.isThundering() ? Sky.THUNDER : level.isRaining() ? Sky.RAIN : Sky.CLEAR;
            var day = ChronicleSavedData.of(level).days(village.id()).stream().filter(kept -> kept.day() == village.day())
                    .findFirst().orElse(DayLedger.of(-1));
            if (!day.seen() || day.sky() != sky || day.population() != 4 || day.condition().isEmpty()) {
                problems.add("the day keeps the sky (" + sky + ") and how the village fares, got " + day);
            }

            village.shrinkPopulation(4);
            village.life().chronicle().record(village.day(), "emptied", 0);
            DayWitness.look(dimension);
            var book = VillageInfo.book(dimension, village, level.getGameTime());
            var page = book.days().getLast();
            var keys = page.phrases().stream().map(ChroniclePage.Phrase::key).toList();
            if (!page.tone().equals("abandoned") || keys.stream().noneMatch(key -> key.startsWith("citymustgrow.day.fact.emptied."))
                    || keys.stream().noneMatch(key -> key.startsWith("citymustgrow.day.close.abandoned."))
                    || keys.stream().noneMatch(key -> key.matches("citymustgrow\\.day\\.sky\\.[a-z]+\\.empty\\.\\d"))) {
                problems.add("its last page is told in an abandoned voice, got " + page.tone() + " " + keys);
            }
        } finally {
            villages(helper).remove(village.id());
        }
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.succeed();
    }

    private static Actor villager(GameTestHelper helper, BlockPos at) {
        var villager = GameTestSupport.townsfolk(helper, at);
        villager.setNoAi(true);
        return villager;
    }

    private static DimensionRuntime dimension(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension()).orElseThrow();
    }

    /** An outlaw of ours is told as a bandit whatever body he wears; any other foe by its own kind. */
    static void anOutlawIsToldAsABandit(GameTestHelper helper) {
        var zombie = helper.spawn(EntityType.ZOMBIE, 1, 2, 1);
        helper.assertTrue(DayWitness.kind(zombie).equals("minecraft:zombie"), "a zombie is a zombie: " + DayWitness.kind(zombie));
        zombie.addTag(Foes.OUTLAW);
        helper.assertTrue(DayWitness.kind(zombie).equals(DayWitness.BANDIT), "an outlaw is a bandit: " + DayWitness.kind(zombie));
        zombie.discard();
        helper.succeed();
    }
}
