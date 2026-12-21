package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.townsfolk;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.trade;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.common.forge.ForgeContent;
import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.forge.Station;
import com.devscafe.citymustgrow.common.forge.StationBlock;
import com.devscafe.citymustgrow.common.forge.StationBlockEntity;
import com.devscafe.citymustgrow.common.smith.ArmourySavedData;
import com.devscafe.citymustgrow.common.smith.SmithWork;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/** The village weaponsmith at its forge (decision forja-e-armas, section 5). */
final class SmithGameTests {

    private SmithGameTests() {
    }

    /**
     * A master weaponsmith with iron and charcoal in the village's stock makes a weapon through the
     * stations, as a player would: the forge lit and holding, the hot piece in its hand, blows on the
     * anvil; sent away in the middle of the forging it comes back to the same piece; and one weapon,
     * paid for once, lies in the village's armoury.
     */
    static void aVillageWeaponsmithMakesAWeaponThroughTheStationsAndResumesWhenSentAway(GameTestHelper helper) {
        aSmithMakesAWeapon(helper, 5, true, "balanced");
    }

    /**
     * A novice at the same shop makes the same spear worse, by what it does at the stations and not by
     * a draw: it takes the metal off the fire too soon, strikes it cold twice before it takes it back,
     * and stops short of an edge. The record of that work gives a common spear where the master's is balanced.
     */
    static void aNoviceWeaponsmithMakesAPoorerWeaponThanAMaster(GameTestHelper helper) {
        aSmithMakesAWeapon(helper, 1, false, "common");
    }

    private static void aSmithMakesAWeapon(GameTestHelper helper, int skill, boolean calledAway, String quality) {
        var level = helper.getLevel();
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var site = new BlockPos(2, 1, 2);
        helper.setBlock(site, Blocks.GRINDSTONE);
        var stations = List.of(Station.FORGE, Station.ANVIL, Station.QUENCH_TUB, Station.GRINDSTONE, Station.BENCH);
        // A shop to walk about in: the fire and the anvil on one side, the tub, the wheel and the bench across.
        var places = List.of(new BlockPos(4, 1, 1), new BlockPos(7, 1, 1), new BlockPos(9, 1, 4), new BlockPos(7, 1, 7), new BlockPos(4, 1, 7));
        for (int each = 0; each < stations.size(); each++) {
            helper.setBlock(places.get(each), stations.get(each).block());
        }
        var forge = helper.absolutePos(places.get(0));
        var anvil = helper.absolutePos(places.get(1));
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(7, 1, 5))), Landscape.PLAINS), "Forja Teste",
                level.getSeed(), level.getGameTime());
        level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).markGarrisoned(village.id(), level.getGameTime());
        // Enough for one weapon: the charcoal of a second is not there.
        village.stockpile().deposit(SmithWork.IRON, 2);
        village.stockpile().deposit(SmithWork.CHARCOAL, 2);
        village.stockpile().deposit(ResourceId.parse("minecraft:bread"), 64);
        villages(helper).save(village);
        var smith = townsfolk(helper, new BlockPos(3, 1, 4));
        trade(smith, VillagerProfession.WEAPONSMITH, skill);
        smith.holdWorkstation(helper.absolutePos(site));
        var data = ArmourySavedData.of(level);
        boolean[] seen = new boolean[6];
        helper.onEachTick(() -> {
            long now = level.getGameTime();
            var onForge = level.getBlockState(forge);
            seen[0] |= onForge.getValue(StationBlock.LIT) && onForge.getValue(StationBlock.HOLDING);
            var hand = smith.getMainHandItem();
            seen[1] |= MetalItem.is(hand, ForgeContent.WORKPIECE) && MetalItem.band(hand, now).workable();
            var onAnvil = level.getBlockEntity(anvil) instanceof StationBlockEntity station ? station.held() : net.minecraft.world.item.ItemStack.EMPTY;
            var struck = MetalItem.piece(onAnvil);
            boolean forging = struck != null && struck.hotBlows() > 0 && MetalItem.is(hand, ForgeContent.HAMMER);
            seen[5] |= struck != null && struck.coldBlows() > 0;
            if (forging && !seen[2] && calledAway) {
                // Called away in the middle of the forging: the piece stays on the anvil, the job is kept.
                smith.followOrdersUntil(now + 60);
            }
            seen[2] |= forging;
            seen[3] |= seen[2] && smith.underOrders() && data.job(smith.getUUID()).isPresent();
            seen[4] |= MetalItem.is(hand, ForgeContent.PART);
        });
        helper.succeedWhen(() -> {
            var current = villages(helper).find(village.id()).orElseThrow();
            var weapons = data.weapons(village.id());
            helper.assertTrue(weapons.size() == 1 && data.job(smith.getUUID()).isEmpty(), "one weapon should lie in the armoury, there are "
                    + weapons.size() + " at stage " + SmithWork.stage(level, smith));
            helper.assertTrue(seen[0], "the forge should have burnt with the piece on it");
            helper.assertTrue(seen[1], "the smith should have carried the hot piece in its hand");
            helper.assertTrue(seen[2], "the smith should have struck the piece on the anvil, hammer in hand");
            helper.assertTrue(seen[3] == calledAway, "the job should have waited while the smith was called away");
            helper.assertTrue(seen[5] == (skill < 3), "only a novice strikes the metal cold: " + seen[5]);
            helper.assertTrue(seen[4], "the smith should have carried the forged head on");
            var weapon = weapons.get(0);
            helper.assertTrue(Armouries.current().valid(weapon) && weapon.family().equals("spear") && weapon.material().equals("wrought_iron")
                    && weapon.maker().equals(smith.getName().getString()), "the weapon should be the spear ordered, by this smith: " + weapon);
            helper.assertTrue(weapon.quality().equals(quality),
                    "a smith of level " + skill + " should make a " + quality + " spear, made a " + weapon.quality());
            long iron = current.stockpile().amount(SmithWork.IRON);
            helper.assertTrue(iron < 2 && current.stockpile().amount(SmithWork.CHARCOAL) == 0, "the stock should have paid for one weapon, once: iron "
                    + iron + ", charcoal " + current.stockpile().amount(SmithWork.CHARCOAL));
            helper.assertTrue(smith.getMainHandItem().isEmpty(), "the smith's hands should be empty again");
            smith.discard();
            data.forget(village.id());
            villages(helper).remove(village.id());
            helper.setBlock(site, Blocks.AIR);
            places.forEach(place -> helper.setBlock(place, Blocks.AIR));
        });
    }

    /**
     * With nobody watching, the forge's chain makes weapons as a count in the village's stock
     * (decision forja-e-armas §5); the village takes them into its armoury as the weapons its smith
     * would have been asked for (here the two it keeps for sale), plainly made, and what nobody asks
     * for stays a count.
     */
    static void weaponsMadeUnseenAreTakenIntoTheArmouryAsTheWeaponsAsked(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(0, 1, 0))), Landscape.PLAINS), "Cadeia Teste",
                level.getSeed(), level.getGameTime());
        level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).markGarrisoned(village.id(), level.getGameTime());
        village.stockpile().deposit(ResourceId.parse("minecraft:bread"), 64);
        villages(helper).save(village);
        var data = ArmourySavedData.of(level);
        int none = SmithWork.takeIn(level, village);
        village.stockpile().deposit(SmithWork.WEAPONS, 3);
        int taken = SmithWork.takeIn(level, village);
        var weapons = data.weapons(village.id());
        long left = villages(helper).find(village.id()).orElseThrow().stockpile().amount(SmithWork.WEAPONS);
        boolean sound = weapons.stream().allMatch(weapon -> Armouries.current().valid(weapon) && weapon.quality().equals("common"));
        var kinds = weapons.stream().map(com.devscafe.citymustgrow.core.weapon.Arming::of).toList();
        int again = SmithWork.takeIn(level, village);
        data.forget(village.id());
        villages(helper).remove(village.id());
        helper.assertTrue(none == 0, "with no weapons in the stock nothing is taken in");
        helper.assertTrue(taken == 2 && left == 1 && again == 0, "two weapons for sale should be taken in and the third stay a count: taken "
                + taken + ", left " + left + ", again " + again);
        helper.assertTrue(sound && kinds.equals(SmithWork.FOR_SALE), "they should be the weapons kept for sale, plainly made: " + weapons);
        helper.succeed();
    }

    /**
     * A weaponsmith sells the mod's weapons (decision forja-e-armas §5): among the offers of a smith of
     * the third level are a real weapon stack of ours, a balanced arming sword of wrought iron with its
     * recipe on it, and a part; a master's is of tempered steel; another trade sells none.
     */
    static void aWeaponsmithOffersWeaponsOfOursAndParts(GameTestHelper helper) {
        var smith = townsfolk(helper, new BlockPos(0, 1, 0));
        smith.setNoAi(true);
        trade(smith, VillagerProfession.WEAPONSMITH, 3);
        var offers = smith.getOffers();
        var sold = offers.stream().map(offer -> offer.getResult())
                .filter(stack -> stack.is(com.devscafe.citymustgrow.common.weapon.WeaponItem.get())).toList();
        var recipe = sold.isEmpty() ? java.util.Optional.<com.devscafe.citymustgrow.core.weapon.WeaponRecipe>empty()
                : com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(sold.getFirst());
        boolean part = offers.stream().anyMatch(offer -> MetalItem.is(offer.getResult(), ForgeContent.PART)
                && MetalItem.piece(offer.getResult()).part().equals("guard_straight_cross"));
        boolean priced = offers.stream().filter(offer -> offer.getResult().is(com.devscafe.citymustgrow.common.weapon.WeaponItem.get()))
                .allMatch(offer -> offer.getBaseCostA().is(net.minecraft.world.item.Items.EMERALD) && offer.getBaseCostA().getCount() == 12);
        String name = smith.getName().getString();
        int size = offers.size();
        var masters = com.devscafe.citymustgrow.common.smith.SmithWares.offersFor(VillagerProfession.WEAPONSMITH, 5, 1L, "Mestre");
        var best = masters.isEmpty() ? java.util.Optional.<com.devscafe.citymustgrow.core.weapon.WeaponRecipe>empty()
                : com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(masters.getFirst().getResult());
        boolean others = com.devscafe.citymustgrow.common.smith.SmithWares.offersFor(VillagerProfession.FARMER, 3, 1L, "x").isEmpty();
        smith.discard();
        helper.assertTrue(sold.size() == 1 && recipe.isPresent(), "a weaponsmith of the third level should offer one weapon of ours among its "
                + size + " offers");
        helper.assertTrue(recipe.get().family().equals("arming_sword") && recipe.get().material().equals("wrought_iron")
                        && recipe.get().quality().equals("balanced") && recipe.get().maker().equals(name)
                        && Armouries.current().valid(recipe.get()), "it should be a balanced arming sword of wrought iron, its own make: " + recipe);
        helper.assertTrue(part && priced, "and a part, the weapon for twelve emeralds");
        helper.assertTrue(masters.size() == 2 && best.filter(weapon -> weapon.material().equals("steel") && weapon.quality().equals("tempered"))
                .isPresent(), "a master sells tempered steel: " + best);
        helper.assertTrue(others, "other trades sell no weapons of ours");
        helper.succeed();
    }
}
