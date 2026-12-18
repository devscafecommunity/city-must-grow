package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Zombie;

/** Decision {@code geracao-de-vilas.md} §10: a village's first days are a truce. */
final class TruceGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);

    private TruceGameTests() {
    }

    /**
     * In its first days the monsters the world spawns on a village's land are driven off, before
     * they reach its people; one somebody keeps is left. A village founded longer ago than the
     * truce keeps the night as it comes.
     */
    static void aVillagesFirstDaysAreATruceFromTheMonstersOfTheNight(GameTestHelper helper) {
        var level = helper.getLevel();
        var truce = dimension(helper).truce();
        var problems = new ArrayList<String>();
        var monsters = new ArrayList<Zombie>();
        var young = found(helper, "Trégua Teste", level.getGameTime());
        try {
            var wild = zombie(helper, false, monsters);
            var kept = zombie(helper, true, monsters);
            truce.step();
            if (!wild.isRemoved()) {
                problems.add("a monster the night brought onto a new village's land should be driven off");
            }
            if (kept.isRemoved()) {
                problems.add("a monster somebody keeps is left alone");
            }
        } finally {
            villages(helper).remove(young.id());
        }
        int truceDays = CityMustGrow.running().orElseThrow().configFile().config().boom().truceDays();
        var old = found(helper, "Velha Teste", level.getGameTime() - (truceDays + 1L) * GameTime.TICKS_PER_DAY);
        try {
            var wild = zombie(helper, false, monsters);
            truce.step();
            if (wild.isRemoved()) {
                problems.add("past its " + truceDays + " days of truce a village keeps the night as it comes");
            }
        } finally {
            villages(helper).remove(old.id());
            monsters.forEach(net.minecraft.world.entity.Entity::discard);
        }
        helper.assertTrue(truceDays == Boom.DEFAULT.truceDays(), "the server runs the shipped truce, " + truceDays + " days");
        helper.assertTrue(problems.isEmpty(), problems.toString());
        helper.succeed();
    }

    private static Village found(GameTestHelper helper, String name, long gameTime) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8))),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), name,
                level.getSeed(), gameTime);
        village.growPopulation(4);
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        return village;
    }

    /** A zombie by the center, as the world spawns them ({@code kept}: one somebody keeps). */
    private static Zombie zombie(GameTestHelper helper, boolean kept, List<Zombie> spawned) {
        var level = helper.getLevel();
        var zombie = EntityType.ZOMBIE.create(level, EntitySpawnReason.NATURAL);
        if (zombie == null) {
            throw helper.assertionException(net.minecraft.network.chat.Component.literal("no zombie"));
        }
        var at = helper.absolutePos(CENTER.east(3));
        zombie.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        if (kept) {
            zombie.setPersistenceRequired();
        }
        level.addFreshEntity(zombie);
        spawned.add(zombie);
        return zombie;
    }

    private static DimensionRuntime dimension(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension()).orElseThrow();
    }
}
