package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.townsfolk;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.trade;

import com.devscafe.citymustgrow.common.apprentice.Apprentices;
import com.devscafe.citymustgrow.common.forge.BenchMenus;
import com.devscafe.citymustgrow.common.forge.ForgeContent;
import com.devscafe.citymustgrow.common.forge.ForgeRules;
import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.forge.Station;
import com.devscafe.citymustgrow.common.forge.StationBlock;
import com.devscafe.citymustgrow.common.forge.StationBlockEntity;
import com.devscafe.citymustgrow.common.forge.Stations;
import com.devscafe.citymustgrow.common.guide.GuideBookItem;
import com.devscafe.citymustgrow.common.smith.ArmourySavedData;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeship;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships.Report;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships.Verdict;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.Goal;
import com.devscafe.citymustgrow.core.apprentice.Ledger;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.SmithsCraft;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import com.devscafe.citymustgrow.protocol.ArmourersBenchMenu;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Apprenticeships in the world (decision aprendizes): a player is taken on by a weaponsmith, the
 * chapters' goals are met by the player's own clicks on the stations, and the ranks give what they
 * promise.
 */
final class ApprenticeGameTests {

    private ApprenticeGameTests() {
    }

    private static BlockPos station(GameTestHelper helper, Station station, int height) {
        var pos = new BlockPos(0, height, 0);
        helper.setBlock(pos, station.block());
        return helper.absolutePos(pos);
    }

    private static Stations.Step click(GameTestHelper helper, ServerPlayer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var station = ((StationBlock) helper.getLevel().getBlockState(pos).getBlock()).station();
        return Stations.use(station, helper.getLevel(), pos, player, player.getMainHandItem());
    }

    private static int books(ServerPlayer player) {
        int books = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(GuideBookItem.get())) {
                books += inventory.getItem(slot).getCount();
            }
        }
        return books;
    }

    private static Apprenticeship now(ServerPlayer player) {
        return Apprentices.ledger(player.level(), player.getUUID()).current().orElseThrow();
    }

    /** Reports to the master and expects the chapter {@code ended} to end. */
    private static void ends(GameTestHelper helper, ServerPlayer player, Craft craft, String ended) {
        var before = now(player);
        var reported = Apprentices.report(player, craft, "");
        helper.assertTrue(reported.report() == Report.NEXT && reported.ended().orElseThrow().id().equals(ended),
                "the chapter " + ended + " should end with the master, got " + reported.report() + " at chapter "
                        + before.chapter() + " with " + before.progress());
    }

    /**
     * A weaponsmith takes a player on and hands the forge's manual over once; a master of another
     * craft refuses someone bound; the apprentice's chapters are done by real clicks on the stations
     * up to a spear of the player's own left at the armoury, which makes a journeyman, whose bench
     * fits better shafts; the journeyman's road has another way where there is no other smith; and
     * leaving costs days. With apprenticeships switched off nobody is taken on and the forge works.
     */
    static void anApprenticeRisesToJourneymanByRealWorkAtTheStations(GameTestHelper helper) {
        var level = helper.getLevel();
        var forge = station(helper, Station.FORGE, 1);
        var bloomery = station(helper, Station.BLOOMERY, 3);
        var anvil = station(helper, Station.ANVIL, 5);
        var tub = station(helper, Station.QUENCH_TUB, 7);
        var wheel = station(helper, Station.GRINDSTONE, 9);
        var master = townsfolk(helper, new BlockPos(0, 11, 0));
        master.setNoAi(true);
        master.setNoGravity(true);
        trade(master, VillagerProfession.WEAPONSMITH, 3);
        var player = connectPlayer(helper, "Aprendiz");
        var village = new VillageId(UUID.randomUUID());
        var craft = Apprentices.taughtBy(master).orElseThrow();
        String who = master.getUUID().toString();
        int tongsSlot = 9;
        player.getInventory().setItem(tongsSlot, new ItemStack(ForgeContent.item(ForgeContent.TONGS)));

        // Switched off: nobody is taken on, and the forge is anyone's all the same.
        var wired = Apprentices.enabledBy(() -> false);
        boolean refusedOff;
        boolean worksOff;
        try {
            refusedOff = !Apprentices.ask(player, craft, who, village.value().toString(), 0, false).verdict().taken()
                    && !Apprentices.ledger(level, player.getUUID()).bound() && books(player) == 0;
            worksOff = click(helper, player, forge, new ItemStack(Items.CHARCOAL)).done();
        } finally {
            Apprentices.enabledBy(wired);
        }
        helper.assertTrue(refusedOff, "with apprenticeships off nobody should be taken on");
        helper.assertTrue(worksOff, "with apprenticeships off the forge should still take charcoal");

        // Taken on, the book handed over once; a second master of another craft refuses.
        var taken = Apprentices.ask(player, craft, who, village.value().toString(), 0, false);
        helper.assertTrue(taken.verdict() == Verdict.TAKEN_ON && books(player) == 1, "the smith should take the player on and hand the book: "
                + taken.verdict() + ", books " + books(player));
        helper.assertTrue(Apprentices.ask(player, craft, who, village.value().toString(), 0, false).verdict() == Verdict.YOURS
                && books(player) == 1, "asked again, the master hands no second book");
        var other = new Craft("test_baker", "citymustgrow:baker", "", craft.chapters(), 0, 3, 0);
        var bound = Apprentices.ask(player, other, UUID.randomUUID().toString(), village.value().toString(), 50, false);
        helper.assertTrue(bound.verdict() == Verdict.BOUND && bound.line().endsWith("refuse.bound")
                && now(player).craft().equals(SmithsCraft.ID), "a master of another craft should refuse someone bound: " + bound.verdict());
        helper.assertTrue(Apprentices.report(player, craft, "").report() == Report.NOT_YET, "nothing done, nothing to report");

        // Fire: two charcoal and a light.
        click(helper, player, forge, new ItemStack(Items.CHARCOAL));
        helper.assertTrue(now(player).progress("stoke") == 1 && now(player).progress("light") == 0, "one piece of charcoal is half the goal");
        click(helper, player, forge, new ItemStack(Items.CHARCOAL));
        helper.assertTrue(click(helper, player, forge, new ItemStack(Items.FLINT_AND_STEEL)).done(), "the forge should light");
        ends(helper, player, craft, "fire");
        helper.assertTrue(click(helper, player, forge, new ItemStack(Items.IRON_INGOT)).done(), "the lit forge should take an ingot");

        // The bloom: ore, charcoal, a light, and the bellows all along the burn.
        click(helper, player, bloomery, new ItemStack(Items.RAW_IRON));
        click(helper, player, bloomery, new ItemStack(Items.CHARCOAL));
        helper.assertTrue(click(helper, player, bloomery, new ItemStack(Items.FLINT_AND_STEEL)).done(), "the loaded bloomery should light");
        var furnace = (StationBlockEntity) level.getBlockEntity(bloomery);
        for (int tick = 0; tick < 1300 && level.getBlockState(bloomery).getValue(StationBlock.LIT); tick++) {
            if (tick % 30 == 0) {
                click(helper, player, bloomery, ItemStack.EMPTY);
            }
            Stations.tick(level, bloomery, level.getBlockState(bloomery), furnace);
        }
        float whole = player.getHealth();
        var collected = click(helper, player, bloomery, ItemStack.EMPTY);
        helper.assertTrue(collected.done() && collected.message().endsWith("bloomery.collected") && player.getHealth() == whole,
                "the blooms should be drawn, with tongs and no burn: " + collected.message());
        helper.assertTrue(now(player).progress("pump") == 8 && now(player).progress("collect") == 1,
                "the bellows and the bloom should count: " + now(player).progress());
        ends(helper, player, craft, "bloom");

        helper.runAfterDelay(150, () -> {
            try {
                // Heat: out of the fire red, with the tongs.
                var took = click(helper, player, forge, ItemStack.EMPTY);
                helper.assertTrue(took.message().endsWith("taken.red"), "after a while in the fire the ingot should be red: " + took.message());
                ends(helper, player, craft, "heat");

                // Blows: a spearhead without one cold blow.
                var piece = player.getMainHandItem().copy();
                helper.assertTrue(click(helper, player, anvil, piece).done(), "the anvil should take the piece");
                helper.assertTrue(Stations.template(level, anvil, "spear_leaf").done(), "the piece should be enough for a spearhead");
                int blows = ForgeRules.current().need(Armouries.current().part("spear_leaf").orElseThrow()).orElseThrow().blows();
                var hammer = new ItemStack(ForgeContent.item(ForgeContent.HAMMER));
                for (int blow = 0; blow < blows; blow++) {
                    click(helper, player, anvil, hammer);
                    hammer = player.getMainHandItem();
                }
                helper.assertTrue(now(player).progress("forge_head") == 1 && now(player).remarked().contains("blows/clean"),
                        "the forged head should count, and the master remark on a clean one: " + now(player));
                ends(helper, player, craft, "blows");

                // The quench, red; then the wheel until keen.
                helper.assertTrue(click(helper, player, anvil, ItemStack.EMPTY).done(), "a bare hand takes the head");
                var head = player.getMainHandItem();
                click(helper, player, tub, new ItemStack(Items.WATER_BUCKET));
                var quenched = click(helper, player, tub, head);
                helper.assertTrue(quenched.message().endsWith("tub.right"), "the red head should harden right: " + quenched.message());
                ends(helper, player, craft, "quench");
                for (int pass = 0; pass < ForgeRules.current().grindSweetFrom(); pass++) {
                    click(helper, player, wheel, head);
                }
                helper.assertTrue(now(player).progress("keen") == 1, "a keen edge should count: " + MetalItem.piece(head));
                ends(helper, player, craft, "wheel");

                // The bench: a whole spear, common as an apprentice fits it, left at the armoury.
                var menu = new ArmourersBenchMenu(1, player.getInventory(), BenchMenus.BENCH);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                menu.getSlot(Slot.HEAD.ordinal()).set(head.copy());
                menu.getSlot(Slot.GRIP.ordinal()).set(MetalItem.part("shaft_spear", "", "common"));
                helper.assertTrue(menu.hasWeapon(), "a head and a shaft should be a spear");
                var spear = menu.getSlot(ArmourersBenchMenu.RESULT).getItem().copy();
                var made = WeaponItem.recipe(spear).orElseThrow();
                helper.assertTrue(made.family().equals("spear") && made.quality().equals("common") && made.maker().equals("Aprendiz"),
                        "an apprentice's wrought spear is common: " + made);
                menu.quickMoveStack(player, ArmourersBenchMenu.RESULT);
                helper.assertTrue(now(player).progress("assemble") == 1, "taking the spear off the bench should count: " + now(player).progress());
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    if (WeaponItem.recipe(player.getInventory().getItem(slot)).isPresent()) {
                        player.getInventory().setItem(slot, ItemStack.EMPTY);
                    }
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, spear);
                var armoury = ArmourySavedData.of(level);
                boolean left = Apprentices.leaveAtTheArmoury(player, village);
                int kept = armoury.weapons(village).size();
                armoury.forget(village);
                helper.assertTrue(left && kept == 1 && player.getMainHandItem().isEmpty(), "the armoury should take the spear: " + left + ", holds " + kept);
                var journeyman = Apprentices.report(player, craft, "");
                helper.assertTrue(journeyman.rank().equals(Optional.of(Rank.JOURNEYMAN)) && Apprentices.smith(player) == Rank.JOURNEYMAN,
                        "the spear at the armoury should make a journeyman: " + journeyman.report());
                helper.assertTrue(player.getInventory().contains(stack -> stack.is(Items.EMERALD)), "and pay the chapter's emeralds");

                // The rank's fittings: the same parts make a better spear at a journeyman's bench.
                var parts = List.of(MetalItem.part("spear_leaf", "wrought_iron", "balanced"), ItemStack.EMPTY,
                        MetalItem.part("shaft_spear", "", "common"), ItemStack.EMPTY);
                String plain = Stations.assemble(parts, 0, "x", 1L).recipe().orElseThrow().quality();
                String ranked = BenchMenus.BENCH.assemble(parts, 0, player, 1L).weapon().isEmpty() ? "" : WeaponItem.recipe(
                        BenchMenus.BENCH.assemble(parts, 0, player, 1L).weapon()).orElseThrow().quality();
                helper.assertTrue(plain.equals("common") && ranked.equals("balanced"),
                        "a journeyman's shaft should lift the spear: " + plain + " against " + ranked);

                // The journeyman's road where there is no other smith: another way, said by the master.
                helper.assertTrue(Apprenticeships.goals(craft, now(player)).stream().map(Goal::id).toList().equals(List.of("letter", "steel")),
                        "the road first asks for another master");
                Apprentices.without(player, craft);
                helper.assertTrue(Apprenticeships.goals(craft, now(player)).stream().map(Goal::id).toList().equals(List.of("steel", "steel_head")),
                        "without one it is done at home: " + Apprenticeships.goals(craft, now(player)));

                // Leaving: the rank is kept, and no master takes the player on for some days.
                helper.assertTrue(Apprentices.abandon(player), "a bound player can leave");
                var free = Apprentices.ledger(level, player.getUUID());
                var soon = Apprentices.ask(player, craft, who, village.value().toString(), 0, false);
                helper.assertTrue(!free.bound() && free.rank(SmithsCraft.ID) == Rank.JOURNEYMAN && soon.verdict() == Verdict.TOO_SOON
                        && free.freeFrom() == com.devscafe.citymustgrow.common.quest.Quests.today(level) + craft.abandonDays(),
                        "leaving should keep the rank and cost days: " + free + ", then " + soon.verdict());
            } finally {
                Apprentices.data(level).put(player.getUUID(), Ledger.EMPTY);
                level.getServer().getPlayerList().remove(player);
                master.discard();
            }
            helper.succeed();
        });
    }

    /**
     * The masterpiece: the master hands back a sword of iron and one made by another hand, each
     * with its line, takes a steel one of the journeyman's own, and the profession is the player's:
     * free for another craft, with a master's fittings at the bench that someone who is no smith
     * cannot match.
     */
    static void theMasterpieceIsJudgedUntilItPassesAndGivesTheProfession(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = connectPlayer(helper, "Oficial");
        try {
            var craft = com.devscafe.citymustgrow.common.apprentice.Crafts.craft(SmithsCraft.ID).orElseThrow();
            int last = craft.chapters().size() - 1;
            Apprentices.data(level).put(player.getUUID(), new Ledger(Optional.of(new Apprenticeship(SmithsCraft.ID, "master", "village",
                    last, Map.of(), 1, 1, false, Map.of(), List.of())), Map.of(SmithsCraft.ID, Rank.JOURNEYMAN), 0));
            var armoury = Armouries.current();
            var iron = armoury.sample("arming_sword", "wrought_iron", "balanced", 0).orElseThrow().madeBy("Oficial");
            var anothers = armoury.sample("arming_sword", "steel", "tempered", 0).orElseThrow().madeBy("Outro");
            var good = armoury.sample("arming_sword", "steel", "balanced", 0).orElseThrow().madeBy("Oficial");

            player.setItemInHand(InteractionHand.MAIN_HAND, WeaponItem.stack(iron).orElseThrow());
            boolean ironTaken = Apprentices.show(player, "master");
            helper.assertTrue(!ironTaken && !player.getMainHandItem().isEmpty() && now(player).remarked().contains("masterpiece/iron"),
                    "an iron sword should be handed back with a word: " + now(player).remarked());
            helper.assertTrue(Apprentices.report(player, craft, "").report() == Report.NOT_YET, "a failed masterpiece ends nothing");
            player.setItemInHand(InteractionHand.MAIN_HAND, WeaponItem.stack(anothers).orElseThrow());
            helper.assertTrue(!Apprentices.show(player, "master") && now(player).remarked().contains("masterpiece/not_yours"),
                    "another's sword should be handed back: " + now(player).remarked());
            player.setItemInHand(InteractionHand.MAIN_HAND, WeaponItem.stack(good).orElseThrow());
            helper.assertTrue(Apprentices.show(player, "master") && player.getMainHandItem().isEmpty(), "a good steel sword of one's own is taken");
            var judged = Apprentices.report(player, craft, "");
            var ledger = Apprentices.ledger(level, player.getUUID());
            helper.assertTrue(judged.report() == Report.MASTERED && ledger.mastered(SmithsCraft.ID) && !ledger.bound(),
                    "the masterpiece should give the profession and free the player: " + judged.report() + " " + ledger);
            var other = new Craft("test_baker", "citymustgrow:baker", "", craft.chapters(), 0, 3, 0);
            helper.assertTrue(Apprentices.ask(player, other, "baker", "village", 0, false).verdict() == Verdict.TAKEN_ON,
                    "with the profession another craft may be begun");

            var parts = List.of(MetalItem.part("blade_type_xii", "steel", "tempered"), MetalItem.part("guard_straight_cross", "steel", "tempered"),
                    MetalItem.part("grip_leather", "", "common"), MetalItem.part("pommel_wheel", "steel", "tempered"));
            WeaponRecipe plain = Stations.assemble(parts, 0, "x", 1L).recipe().orElseThrow();
            WeaponRecipe masters = WeaponItem.recipe(BenchMenus.BENCH.assemble(parts, 0, player, 1L).weapon()).orElseThrow();
            helper.assertTrue(plain.quality().equals("balanced") && masters.quality().equals("tempered"),
                    "a master's faultless steel sword should be tempered where another's is balanced: " + plain.quality() + ", " + masters.quality());
        } finally {
            Apprentices.data(level).put(player.getUUID(), Ledger.EMPTY);
            level.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
