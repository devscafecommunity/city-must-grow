package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.CensusPanel;
import com.devscafe.citymustgrow.protocol.GarrisonPanel;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * What the screens are told to show our people whole in 3D (decision ui-kit §figuras): a knight of
 * the garrison and of the census, with his sword and shield, on his warhorse in iron as his troop
 * rides it; on the very horse he rides when he rides one; and, far away, as his troop dresses him,
 * with the face he would wear.
 */
final class FigureGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final ResourceId KNIGHT = ResourceId.parse("citymustgrow:troop/plains/knight");
    private static final Gear.Mount WARHORSE = new Gear.Mount("minecraft:horse", "minecraft:iron_horse_armor");

    private FigureGameTests() {
    }

    static void aKnightIsToldArmedAndMountedNearOnHisOwnHorseAndFarAway(GameTestHelper helper) {
        var village = found(helper);
        try {
            tellTheKnight(helper, village);
        } finally {
            // A failure must not leave the village to shadow the detection tests (MIN_SPACING).
            cleanUp(helper, village);
        }
        helper.succeed();
    }

    private static void tellTheKnight(GameTestHelper helper, Village village) {
        var knight = enlist(helper, village);
        var runtime = runtime(helper);
        var table = helper.absolutePos(CENTER);

        var near = guard(runtime, table, village);
        helper.assertTrue(near.loaded() && near.face().shown(), "the knight is near, with his face: " + near);
        helper.assertTrue(near.gear().worn(Gear.Slot.MAINHAND).equals("minecraft:diamond_sword")
                        && near.gear().worn(Gear.Slot.OFFHAND).equals("minecraft:shield")
                        && near.gear().worn(Gear.Slot.CHEST).equals("minecraft:iron_chestplate"),
                "his sword, shield and mail, as he wears them: " + near.gear());
        helper.assertTrue(near.gear().mount().equals(WARHORSE), "on foot, shown on his troop's warhorse: " + near.gear().mount());
        var censused = person(runtime, village);
        helper.assertTrue(censused.gear().equals(near.gear()), "the census tells the same: " + censused.gear());

        var horse = EntityType.HORSE.create(helper.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        horse.snapTo(knight.getX(), knight.getY(), knight.getZ() + 2, 0, 0);
        horse.setItemSlot(EquipmentSlot.BODY, new ItemStack(Items.GOLDEN_HORSE_ARMOR));
        helper.getLevel().addFreshEntity(horse);
        helper.assertTrue(knight.startRiding(horse, true, false), "the knight mounts the horse");
        var riding = guard(runtime, table, village);
        helper.assertTrue(riding.gear().mount().equals(new Gear.Mount("minecraft:horse", "minecraft:golden_horse_armor")),
                "riding, shown on the very horse he rides: " + riding.gear().mount());

        knight.stopRiding();
        knight.discard();
        horse.discard();
        var away = guard(runtime, table, village);
        helper.assertTrue(!away.loaded() && away.face().shown() && away.face().outfit().equals("troop/plains/knight"),
                "far away, still with the face of his troop: " + away.face());
        helper.assertTrue(away.gear().worn(Gear.Slot.MAINHAND).equals("minecraft:diamond_sword")
                        && away.gear().mount().equals(WARHORSE),
                "far away, dressed as his troop dresses him, on its warhorse: " + away.gear());
        var awayCensused = person(runtime, village);
        helper.assertTrue(!awayCensused.loaded() && awayCensused.gear().mounted(), "the census too: " + awayCensused.gear());
    }

    private static GarrisonPanel.Guard guard(DimensionRuntime runtime, BlockPos table, Village village) {
        var panel = runtime.defense().garrison(table).orElseThrow(() -> new AssertionError("no garrison for " + village.name()));
        return panel.guards().stream().filter(guard -> guard.office().equals(KNIGHT.toString()))
                .findFirst().orElseThrow(() -> new AssertionError("no knight in the garrison: " + panel.guards()));
    }

    private static CensusPanel.Person person(DimensionRuntime runtime, Village village) {
        var panel = runtime.census(village, new MarketOffer.Anchor(0, 0, 0, 8));
        return panel.people().stream().filter(person -> person.job().equals(KNIGHT.toString())).findFirst()
                .orElseThrow(() -> new AssertionError("no knight in the census: " + panel.people()));
    }

    private static Village found(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), "Estrado Teste",
                level.getSeed(), level.getGameTime());
        level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).markGarrisoned(village.id(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }

    private static Actor enlist(GameTestHelper helper, Village village) {
        var level = helper.getLevel();
        village.growPopulation(2);
        var census = village.census();
        var bodies = new ArrayList<Actor>();
        for (var person : census.unbound()) {
            var body = GameTestSupport.townsfolk(helper, CENTER.offset(bodies.size(), 0, 1));
            body.setNoAi(true);
            census.bind(person.id(), body.getUUID());
            bodies.add(body);
        }
        var persona = CityMustGrow.running().orElseThrow().personas().get(KNIGHT).orElseThrow();
        var recruit = Offices.recruits(level, village).getFirst();
        var soldier = Offices.enlist(level, village, recruit, persona);
        soldier.serve(village.id(), village.name(), persona);
        soldier.setNoAi(true);
        level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).hire(village.id(), soldier.getUUID(), level.getGameTime());
        villages(helper).save(village);
        return soldier;
    }

    private static DimensionRuntime runtime(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension()).orElseThrow();
    }

    private static void cleanUp(GameTestHelper helper, Village village) {
        var level = helper.getLevel();
        List<UUID> bodies = village.census().livingPeople().stream().flatMap(person -> person.body().stream()).toList();
        bodies.forEach(id -> Optional.ofNullable(level.getEntity(id)).ifPresent(net.minecraft.world.entity.Entity::discard));
        var rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
        List.copyOf(rosters.hired(village.id())).forEach(guard -> rosters.dismiss(village.id(), guard));
        villages(helper).remove(village.id());
    }
}
