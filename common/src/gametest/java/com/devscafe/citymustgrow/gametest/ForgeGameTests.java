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

    /** A click of {@code player} on the station at {@code pos} with {@code held} in the main hand: the step it took. */
    private static Stations.Step click(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
        var station = ((StationBlock) helper.getLevel().getBlockState(pos).getBlock()).station();
        return Stations.use(station, helper.getLevel(), pos, player, player.getMainHandItem());
    }

    /** The same click through the block itself, as the game makes it; what the block answered. */
    private static net.minecraft.world.InteractionResult clickBlock(GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
                                                                    BlockPos pos, ItemStack held) {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
        return helper.getLevel().getBlockState(pos).useItemOn(player.getMainHandItem(), helper.getLevel(), player,
                net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
    }

    private static void expect(GameTestHelper helper, Stations.Step step, boolean done, String key) {
        helper.assertTrue(step != null && step.done() == done && step.message().equals("citymustgrow.forge." + key),
                "expected " + (done ? "a done " : "a refused ") + key + ", got " + (step == null ? null : step.done() + " " + step.message()));
    }

    private static ItemStack carried(net.minecraft.server.level.ServerPlayer player, net.minecraft.resources.ResourceKey<net.minecraft.world.item.Item> key) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (MetalItem.is(inventory.getItem(slot), key)) {
                return inventory.getItem(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    static void aPlayersClicksTakeMetalFromTheForgeToASharpenedPart(GameTestHelper helper) {
        var level = helper.getLevel();
        var forge = station(helper, Station.FORGE, 1);
        var anvil = station(helper, Station.ANVIL, 3);
        var tub = station(helper, Station.QUENCH_TUB, 5);
        var wheel = station(helper, Station.GRINDSTONE, 7);
        var player = connectPlayer(helper, "Ferreiro");
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        int tongsSlot = 9;

        // The forge: charcoal, flint and steel (through the block itself), an ingot.
        expect(helper, click(helper, player, forge, new ItemStack(Items.FLINT_AND_STEEL)), false, "forge.no_fuel");
        expect(helper, click(helper, player, forge, new ItemStack(Items.CHARCOAL, 2)), true, "forge.stoked_unlit");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "stoking should take one charcoal from the hand");
        var answered = clickBlock(helper, player, forge, new ItemStack(Items.FLINT_AND_STEEL));
        helper.assertTrue(answered.consumesAction(), "the block should take the click, answered " + answered);
        helper.assertTrue(level.getBlockState(forge).getValue(StationBlock.LIT), "flint and steel on the block should light the forge");
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 1, "lighting should wear the flint and steel");
        expect(helper, click(helper, player, forge, new ItemStack(Items.IRON_INGOT, 2)), true, "forge.placed");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "placing should take one ingot from the hand");
        expect(helper, click(helper, player, forge, new ItemStack(Items.IRON_INGOT)), false, "forge.occupied");

        helper.runAfterDelay(150, () -> {
            try {
                // Taken with tongs on the player: no burn, the tongs wear, the piece goes to the inventory.
                player.getInventory().setItem(tongsSlot, new ItemStack(ForgeContent.item(ForgeContent.TONGS)));
                float whole = player.getHealth();
                expect(helper, click(helper, player, forge, player.getInventory().removeItemNoUpdate(tongsSlot)), true, "taken.red");
                helper.assertTrue(player.getHealth() == whole, "with tongs the hot metal should not burn, health " + player.getHealth());
                helper.assertTrue(player.getMainHandItem().getDamageValue() == 1, "taking hot metal should wear the tongs");
                var hot = carried(player, ForgeContent.WORKPIECE);
                helper.assertTrue(!hot.isEmpty() && MetalItem.band(hot, level.getGameTime()) == Heat.Band.RED,
                        "the red-hot workpiece should be in the inventory");
                helper.assertFalse(level.getBlockState(forge).getValue(StationBlock.HOLDING), "the forge should show it is empty");

                // Back on the forge, then taken with a bare hand and no tongs anywhere: it burns.
                player.getInventory().removeItem(hot);
                expect(helper, click(helper, player, forge, hot), true, "forge.placed");
                expect(helper, click(helper, player, forge, ItemStack.EMPTY), true, "taken.red");
                helper.assertTrue(player.getHealth() == whole - 2f, "without tongs red-hot metal should burn the hand, health "
                        + player.getHealth() + " of " + whole);
                var piece = player.getMainHandItem();
                helper.assertTrue(MetalItem.is(piece, ForgeContent.WORKPIECE), "a bare hand should end up holding the workpiece");

                // The anvil: the piece from the hand, the template turned with the tongs and sneaking bare-handed.
                expect(helper, click(helper, player, anvil, piece), true, "anvil.placed");
                helper.assertTrue(player.getMainHandItem().isEmpty(), "placing should empty the hand");
                expect(helper, click(helper, player, anvil, hammer()), false, "anvil.no_template");
                var rules = com.devscafe.citymustgrow.common.forge.ForgeRules.current();
                var wanted = Stations.templates(level, anvil).stream().filter(Forging::edged).findFirst().orElseThrow();
                var tongs = new ItemStack(ForgeContent.item(ForgeContent.TONGS));
                expect(helper, click(helper, player, anvil, tongs), true, "anvil.template");
                String first = MetalItem.piece(((StationBlockEntity) level.getBlockEntity(anvil)).held()).part();
                player.setShiftKeyDown(true);
                expect(helper, click(helper, player, anvil, ItemStack.EMPTY), true, "anvil.template");
                String second = MetalItem.piece(((StationBlockEntity) level.getBlockEntity(anvil)).held()).part();
                helper.assertFalse(first.isEmpty() || first.equals(second), "each click should turn the template: " + first + ", " + second);
                helper.assertFalse(((StationBlockEntity) level.getBlockEntity(anvil)).held().isEmpty(),
                        "a sneaking bare hand turns the template, it does not take the piece");
                int turns = 0;
                while (!MetalItem.piece(((StationBlockEntity) level.getBlockEntity(anvil)).held()).part().equals(wanted.id()) && turns < 200) {
                    boolean withTongs = turns % 2 == 0;
                    player.setShiftKeyDown(!withTongs);
                    expect(helper, click(helper, player, anvil, withTongs ? tongs : ItemStack.EMPTY), true, "anvil.template");
                    turns++;
                }
                player.setShiftKeyDown(false);
                helper.assertTrue(MetalItem.piece(((StationBlockEntity) level.getBlockEntity(anvil)).held()).part().equals(wanted.id()),
                        "turning the template should reach " + wanted.id());

                // The hammer in hand: each click a blow, the last one leaves the part.
                int needed = rules.need(wanted).orElseThrow().blows();
                var held = hammer();
                for (int blow = 1; blow < needed; blow++) {
                    expect(helper, click(helper, player, anvil, held), true, "anvil.blow");
                    held = player.getMainHandItem();
                }
                expect(helper, click(helper, player, anvil, held), true, "anvil.forged");
                helper.assertTrue(player.getMainHandItem().getDamageValue() == needed, "each blow should wear the hammer, worn "
                        + player.getMainHandItem().getDamageValue() + " after " + needed);
                expect(helper, click(helper, player, anvil, player.getMainHandItem()), false, "anvil.done");
                expect(helper, click(helper, player, anvil, tongs), false, "anvil.empty");
                player.getInventory().setItem(tongsSlot, tongs);
                var took = click(helper, player, anvil, ItemStack.EMPTY);
                helper.assertTrue(took.done() && took.message().startsWith("citymustgrow.forge.taken."), "a bare hand takes the part: " + took.message());
                var part = player.getMainHandItem();
                helper.assertTrue(MetalItem.is(part, ForgeContent.PART) && MetalItem.piece(part).part().equals(wanted.id()),
                        "the hand should hold the forged part");
                helper.assertTrue(MetalItem.band(part, level.getGameTime()) == Heat.Band.RED, "the part should still be red");

                // The tub: dry, then filled from a bucket, then the part plunged in.
                expect(helper, click(helper, player, tub, part), false, "tub.dry");
                expect(helper, click(helper, player, tub, new ItemStack(Items.WATER_BUCKET)), true, "tub.filled");
                helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "filling the tub should leave the bucket empty");
                helper.assertTrue(level.getBlockState(tub).getValue(StationBlock.HOLDING), "the tub should show its water");
                expect(helper, click(helper, player, wheel, part), false, "grind.hot");
                expect(helper, click(helper, player, tub, part), true, "tub.right");
                expect(helper, click(helper, player, tub, part), false, "tub.already");

                // The wheel: clicks through the block itself until the edge is keen.
                for (int pass = 1; pass < rules.grindSweetFrom(); pass++) {
                    helper.assertTrue(clickBlock(helper, player, wheel, part).consumesAction(), "the wheel should take the click");
                }
                helper.assertTrue(MetalItem.piece(part).grinding() == rules.grindSweetFrom() - 1, "each click on the wheel is a pass");
                expect(helper, click(helper, player, wheel, part), true, "grind.keen");
                expect(helper, click(helper, player, wheel, new ItemStack(Items.STICK)), false, "grind.not_edged");

                var made = MetalItem.piece(part);
                helper.assertTrue(made.part().equals(wanted.id()) && made.material().equals("wrought_iron") && made.hotBlows() == needed
                        && made.coldBlows() == 0 && made.quench().equals("right") && made.grinding() == rules.grindSweetFrom(),
                        "the part should carry all that was done to it: " + made);
                var iron = com.devscafe.citymustgrow.common.weapon.Armouries.current().material("wrought_iron").orElseThrow();
                helper.assertTrue(made.quality().equals(rules.quality(made.work(), iron, true)) && made.quality().equals("balanced"),
                        "a faultless process on wrought iron (a third of the score is the metal's) should be balanced, got " + made.quality());
                helper.assertTrue(MetalItem.temperature(part, level.getGameTime()) == 0, "the quenched part should be cold");
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
            helper.succeed();
        });
    }
}
