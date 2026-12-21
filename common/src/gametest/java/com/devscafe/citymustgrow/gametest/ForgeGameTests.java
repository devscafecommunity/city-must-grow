package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;

import com.devscafe.citymustgrow.common.forge.BenchMenus;
import com.devscafe.citymustgrow.common.forge.ForgeContent;
import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.forge.Station;
import com.devscafe.citymustgrow.common.forge.StationBlock;
import com.devscafe.citymustgrow.common.forge.StationBlockEntity;
import com.devscafe.citymustgrow.common.forge.Stations;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Heat;
import com.devscafe.citymustgrow.core.weapon.Refusal;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.protocol.ArmourersBenchMenu;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The forge (decision forja-e-armas, phase 2): metal goes from ore to a weapon through every
 * station, by the same server-side steps a player's clicks take, and how it was handled is what the
 * weapon's quality comes from.
 */
final class ForgeGameTests {

    private ForgeGameTests() {
    }

    private static BlockPos station(GameTestHelper helper, Station station, int height) {
        var pos = new BlockPos(0, height, 0);
        helper.setBlock(pos, station.block());
        return helper.absolutePos(pos);
    }

    private static ItemStack hammer() {
        return new ItemStack(ForgeContent.item(ForgeContent.HAMMER));
    }

    static void metalGoesFromTheBloomeryToAWeaponThroughEveryStation(GameTestHelper helper) {
        var level = helper.getLevel();
        var bloomery = station(helper, Station.BLOOMERY, 1);
        var forge = station(helper, Station.FORGE, 3);
        var anvil = station(helper, Station.ANVIL, 5);
        var tub = station(helper, Station.QUENCH_TUB, 7);
        var wheel = station(helper, Station.GRINDSTONE, 9);

        // The bloomery: ore and charcoal, lit, the bellows worked all along: steel blooms, more than the ore.
        helper.assertFalse(Stations.light(level, bloomery).done(), "an empty bloomery should not light");
        var ore = new ItemStack(Items.RAW_IRON, 2);
        var charcoal = new ItemStack(Items.CHARCOAL, 2);
        for (int each = 0; each < 2; each++) {
            helper.assertTrue(Stations.load(level, bloomery, ore).done(), "the bloomery should take ore");
            helper.assertTrue(Stations.load(level, bloomery, charcoal).done(), "the bloomery should take charcoal");
        }
        helper.assertTrue(ore.isEmpty() && charcoal.isEmpty(), "loading should use the ore and the charcoal up");
        helper.assertFalse(Stations.pump(level, bloomery).done(), "the bellows do nothing on a cold bloomery");
        helper.assertTrue(Stations.light(level, bloomery).done(), "a loaded bloomery should light");
        helper.assertTrue(level.getBlockState(bloomery).getValue(StationBlock.LIT), "a lit bloomery should show it");
        var smelting = (StationBlockEntity) level.getBlockEntity(bloomery);
        int ticks = 0;
        while (level.getBlockState(bloomery).getValue(StationBlock.LIT) && ticks < 2 * Stations.BLOOMERY_WORK) {
            if (ticks % Stations.PUMP_TICKS == 0) {
                helper.assertTrue(Stations.pump(level, bloomery).done(), "the bellows should work on a lit bloomery");
            }
            Stations.tick(level, bloomery, level.getBlockState(bloomery), smelting);
            ticks++;
        }
        helper.assertTrue(ticks <= Stations.BLOOMERY_WORK / Stations.BELLOWS_WORK + 1, "the bellows should speed the smelt, took " + ticks);
        helper.assertTrue(level.getBlockState(bloomery).getValue(StationBlock.HOLDING), "a done bloomery should show its blooms");
        var blooms = Stations.collect(level, bloomery);
        helper.assertTrue(blooms.size() == 3, "two ore should give three blooms, got " + blooms.size());
        var fromTheBloomery = blooms.get(0);
        helper.assertTrue(MetalItem.piece(fromTheBloomery).material().equals("steel"), "a bellows-driven burn should give steel, got "
                + MetalItem.piece(fromTheBloomery).material());
        helper.assertTrue(MetalItem.band(fromTheBloomery, level.getGameTime()) == Heat.Band.RED, "blooms should come out red-hot");
        helper.assertTrue(Stations.bloomMaterial(1200, 0).equals("poor_iron"), "a burn with no bellows gives poor iron");

        // The forge: a cold bloom lies on it and stays cold until the forge burns.
        var cold = MetalItem.bloom("steel");
        helper.assertTrue(Stations.place(level, forge, cold).done(), "the forge should take a bloom");
        helper.assertTrue(level.getBlockState(forge).getValue(StationBlock.HOLDING), "a forge with a piece should show it");
        helper.assertFalse(Stations.light(level, forge).done(), "a forge with no fuel should not light");
        helper.runAfterDelay(20, () -> {
            var lying = ((StationBlockEntity) level.getBlockEntity(forge)).held();
            helper.assertTrue(MetalItem.temperature(lying, level.getGameTime()) == 0, "metal should not heat on a cold forge");
            helper.assertTrue(Stations.stoke(level, forge, new ItemStack(Items.CHARCOAL)).done(), "the forge should take charcoal");
            helper.assertTrue(Stations.light(level, forge).done(), "a fuelled forge should light");
        });
        helper.runAfterDelay(170, () -> {
            long now = level.getGameTime();
            var taken = Stations.take(level, forge);
            helper.assertTrue(taken.done(), "the piece should come off the forge");
            var heated = taken.given();
            helper.assertTrue(MetalItem.is(heated, ForgeContent.WORKPIECE), "a bloom on the forge is a workpiece");
            helper.assertTrue(MetalItem.band(heated, now) == Heat.Band.RED, "150 ticks on a burning forge should leave it red, at "
                    + MetalItem.temperature(heated, now));
            helper.assertFalse(level.getBlockState(forge).getValue(StationBlock.HOLDING), "an emptied forge should show it");
            helper.assertTrue(MetalItem.band(fromTheBloomery, now) == Heat.Band.RED, "the bloomery's bloom should still be red, at "
                    + MetalItem.temperature(fromTheBloomery, now));

            // The anvil: one unit is not enough for a blade; a second hot piece is welded on.
            helper.assertTrue(Stations.place(level, anvil, heated).done(), "the anvil should take the hot workpiece");
            helper.assertFalse(Stations.template(level, anvil, "blade_type_xii").done(), "one unit of metal is not a sword blade");
            var welded = Stations.place(level, anvil, fromTheBloomery);
            helper.assertTrue(welded.done(), "a second red-hot piece should weld on: " + welded.message());
            helper.assertFalse(Stations.strike(level, anvil, null, hammer()).done(), "no blow before a template is chosen");
            helper.assertTrue(Stations.template(level, anvil, false).done(), "the template should turn");
            helper.assertTrue(Stations.template(level, anvil, "blade_type_xii").done(), "two units are a sword blade");
            helper.assertFalse(Stations.strike(level, anvil, null, new ItemStack(Items.STICK)).done(), "only the hammer strikes");
            int blows = 0;
            while (MetalItem.is(((StationBlockEntity) level.getBlockEntity(anvil)).held(), ForgeContent.WORKPIECE) && blows < 40) {
                helper.assertTrue(Stations.strike(level, anvil, null, hammer()).done(), "a hot blow should shape the piece");
                blows++;
            }
            helper.assertTrue(blows == 12, "a 660 g blade takes 12 blows, took " + blows);
            var forged = Stations.take(level, anvil).given();
            helper.assertTrue(MetalItem.is(forged, ForgeContent.PART), "the last blow should leave the part");
            var rough = MetalItem.piece(forged);
            helper.assertTrue(rough.part().equals("blade_type_xii") && rough.material().equals("steel") && rough.coldBlows() == 0,
                    "the part should be the blade, of steel, with no flaw: " + rough);
            helper.assertTrue(rough.quality().equals("balanced"), "an unquenched, unsharpened blade is balanced at best, got " + rough.quality());

            // The tub: dry it does nothing; filled, a red-hot part is hardened right.
            helper.assertFalse(Stations.grind(level, wheel, forged, null).done(), "a hot part is not sharpened");
            helper.assertFalse(Stations.quench(level, tub, forged).done(), "a dry tub quenches nothing");
            helper.assertTrue(Stations.fill(level, tub).done(), "the tub should fill");
            helper.assertTrue(Stations.quench(level, tub, forged).done(), "a red-hot part should quench right");
            var hardened = MetalItem.piece(forged);
            helper.assertTrue(hardened.quench().equals("right") && hardened.quality().equals("tempered"),
                    "the right quench should better the part: " + hardened);
            helper.assertTrue(MetalItem.temperature(forged, now) == 0, "a quenched part is cold");
            helper.assertFalse(Stations.quench(level, tub, forged).done(), "a part is quenched once");

            // The wheel: a few passes give a keen edge.
            for (int pass = 0; pass < 8; pass++) {
                Stations.grind(level, wheel, forged, null);
            }
            var keen = MetalItem.piece(forged);
            helper.assertTrue(keen.grinding() == 8 && keen.quality().equals("tempered"), "eight passes give a keen edge: " + keen);
            var overGround = forged.copy();
            for (int pass = 0; pass < 6; pass++) {
                Stations.grind(level, wheel, overGround, null);
            }
            helper.assertFalse(Stations.grind(level, wheel, overGround, null).done(), "grinding on wears the edge thin");

            // The bench: the blade with a guard, a grip and a pommel is a sword of the blade's metal.
            var player = connectPlayer(helper, "Armeiro");
            try {
                var menu = new ArmourersBenchMenu(1, player.getInventory(), BenchMenus.BENCH);
                menu.getSlot(Slot.HEAD.ordinal()).set(forged);
                helper.assertFalse(menu.hasWeapon(), "a blade alone is no weapon");
                helper.assertTrue(menu.refused(BenchMenus.bit(Refusal.Reason.MISSING_PART)), "the bench should say a part is missing");
                menu.getSlot(Slot.GUARD.ordinal()).set(MetalItem.part("guard_straight_cross", "steel", "common"));
                menu.getSlot(Slot.GRIP.ordinal()).set(MetalItem.part("grip_leather", "", "common"));
                menu.getSlot(Slot.POMMEL.ordinal()).set(MetalItem.part("pommel_wheel", "steel", "common"));
                helper.assertTrue(menu.hasWeapon(), "four parts that fit should be a weapon, refusals " + menu.data(ArmourersBenchMenu.REFUSALS));
                var weapon = menu.getSlot(ArmourersBenchMenu.RESULT).getItem();
                var recipe = WeaponItem.recipe(weapon).orElseThrow();
                String expected = Forging.assembled(Map.of(Slot.HEAD, "tempered", Slot.GUARD, "common", Slot.GRIP, "common",
                        Slot.POMMEL, "common"));
                helper.assertTrue(recipe.family().equals("arming_sword") && recipe.partOrNone(Slot.HEAD).equals("blade_type_xii")
                        && recipe.partOrNone(Slot.GUARD).equals("guard_straight_cross") && recipe.partOrNone(Slot.GRIP).equals("grip_leather")
                        && recipe.partOrNone(Slot.POMMEL).equals("pommel_wheel") && recipe.material().equals("steel")
                        && recipe.maker().equals("Armeiro"), "the weapon should be made of the parts laid down: " + recipe);
                helper.assertTrue(recipe.quality().equals(expected) && expected.equals("balanced"),
                        "the weapon's quality should come from its parts, the head most: " + recipe.quality());
                helper.assertTrue(menu.data(ArmourersBenchMenu.DURABILITY) > 0 && menu.data(ArmourersBenchMenu.MASS_DAG) > 90,
                        "the menu should carry the weapon's numbers");
                menu.quickMoveStack(player, ArmourersBenchMenu.RESULT);
                helper.assertTrue(player.getInventory().contains(stack -> WeaponItem.recipe(stack).isPresent()), "the weapon should be taken");
                helper.assertTrue(menu.parts().stream().allMatch(ItemStack::isEmpty) && !menu.hasWeapon(), "taking the weapon uses the parts");
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
            helper.succeed();
        });
    }

    static void aColdBlowFlawsThePieceAndEnoughOfThemShatterIt(GameTestHelper helper) {
        var level = helper.getLevel();
        var anvil = station(helper, Station.ANVIL, 1);
        long now = level.getGameTime();
        helper.assertTrue(Stations.place(level, anvil, new ItemStack(Items.IRON_INGOT)).done(), "the anvil should take an ingot as a workpiece");
        helper.assertTrue(Stations.template(level, anvil, "guard_straight_cross").done(), "an ingot is enough for a guard");
        var cold = Stations.strike(level, anvil, null, hammer());
        helper.assertFalse(cold.done(), "a blow on cold metal shapes nothing");
        var flawed = MetalItem.piece(((StationBlockEntity) level.getBlockEntity(anvil)).held());
        helper.assertTrue(flawed.coldBlows() == 1 && flawed.hotBlows() == 0, "a cold blow is a flaw: " + flawed);
        // Heated again, the flawed piece is still worked, and the flaw stays in what it becomes.
        var piece = Stations.take(level, anvil).given();
        MetalItem.heat(piece, 900, now);
        Stations.place(level, anvil, piece);
        for (int blow = 0; blow < 4; blow++) {
            Stations.strike(level, anvil, null, hammer());
        }
        var guard = Stations.take(level, anvil).given();
        helper.assertTrue(MetalItem.is(guard, ForgeContent.PART) && MetalItem.piece(guard).coldBlows() == 1,
                "the flaw should stay in the part: " + MetalItem.piece(guard));
        var clean = MetalItem.workpiece("wrought_iron", 1);
        MetalItem.heat(clean, 900, now);
        Stations.place(level, anvil, clean);
        Stations.template(level, anvil, "guard_straight_cross");
        for (int blow = 0; blow < 4; blow++) {
            Stations.strike(level, anvil, null, hammer());
        }
        var good = Stations.take(level, anvil).given();
        var rules = com.devscafe.citymustgrow.common.forge.ForgeRules.current();
        var iron = com.devscafe.citymustgrow.common.weapon.Armouries.current().material("wrought_iron").orElseThrow();
        helper.assertTrue(rules.score(MetalItem.piece(good).work(), iron, false) > rules.score(MetalItem.piece(guard).work(), iron, false),
                "a clean piece should score above a flawed one");
        // A white-hot quench of the flawed guard cracks it.
        var tub = station(helper, Station.QUENCH_TUB, 3);
        Stations.fill(level, tub);
        MetalItem.heat(guard, Heat.MAX, now);
        helper.assertFalse(Stations.quench(level, tub, guard).done(), "a white-hot quench is a bad one");
        helper.assertTrue(MetalItem.piece(guard).quality().equals("cracked"), "a flawed part cracks in a white-hot quench: " + MetalItem.piece(guard));
        // Cold blow after cold blow shatters a piece.
        Stations.place(level, anvil, MetalItem.workpiece("wrought_iron", 1));
        Stations.template(level, anvil, "guard_straight_cross");
        for (int blow = 0; blow < Stations.SHATTERING_FLAWS; blow++) {
            Stations.strike(level, anvil, null, hammer());
        }
        helper.assertTrue(((StationBlockEntity) level.getBlockEntity(anvil)).held().isEmpty(), "six cold blows should shatter the piece");
        helper.assertFalse(level.getBlockState(anvil).getValue(StationBlock.HOLDING), "a shattered piece leaves the anvil empty");
        helper.succeed();
    }

    static void theBenchRefusesPartsThatDoNotMakeAWeaponAndSaysWhy(GameTestHelper helper) {
        var parts = List.of(MetalItem.part("blade_type_xii", "steel", "common"), ItemStack.EMPTY,
                MetalItem.part("shaft_pike", "", "common"), ItemStack.EMPTY);
        var assembly = Stations.assemble(parts, 0, "Armeiro", 1);
        helper.assertTrue(assembly.weapon().isEmpty(), "a sword blade on a pike shaft is no weapon");
        var reasons = assembly.refusals().stream().map(Refusal::reason).toList();
        helper.assertTrue(reasons.contains(Refusal.Reason.PART_NOT_FOR_FAMILY), "the bench should say the shaft does not fit, said " + reasons);
        var player = connectPlayer(helper, "Aprendiz");
        try {
            var menu = new ArmourersBenchMenu(1, player.getInventory(), BenchMenus.BENCH);
            menu.getSlot(Slot.HEAD.ordinal()).set(parts.get(0));
            menu.getSlot(Slot.GRIP.ordinal()).set(parts.get(2));
            helper.assertFalse(menu.hasWeapon(), "the menu should show no weapon");
            helper.assertTrue(menu.refused(BenchMenus.bit(Refusal.Reason.PART_NOT_FOR_FAMILY)), "the menu should carry the reason");
            helper.assertFalse(menu.getSlot(Slot.GUARD.ordinal()).mayPlace(parts.get(0)), "a blade does not go in the guard's slot");
            helper.assertFalse(menu.getSlot(Slot.HEAD.ordinal()).mayPlace(new ItemStack(Items.IRON_INGOT)), "an ingot is no part");
            menu.removed(player);
            helper.assertTrue(player.getInventory().contains(stack -> MetalItem.is(stack, ForgeContent.PART)), "closing the bench gives the parts back");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
