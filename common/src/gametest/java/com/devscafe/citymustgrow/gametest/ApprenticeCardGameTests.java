package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.trade;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.apprentice.ApprenticeCards;
import com.devscafe.citymustgrow.common.apprentice.Apprentices;
import com.devscafe.citymustgrow.common.apprentice.Crafts;
import com.devscafe.citymustgrow.common.guide.GuideBookItem;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeship;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.Goal;
import com.devscafe.citymustgrow.core.apprentice.Ledger;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.SmithsCraft;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.devscafe.citymustgrow.protocol.QuestView;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Apprenticeships as the player meets them (decision aprendizes): everything here goes through the
 * use on a person that opens their card and the acts the card's buttons send, which is all a
 * client does.
 */
final class ApprenticeCardGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final com.devscafe.citymustgrow.api.ResourceId EMERALD = com.devscafe.citymustgrow.api.ResourceId.parse("emerald");
    private static final int TREASURY = 100;

    private ApprenticeCardGameTests() {
    }

    /** Two villages, a weaponsmith of each the census knows, and a player standing between them. */
    private record Fixture(GameTestHelper helper, Village home, Village away, InhabitantId master, InhabitantId other, Actor masterBody,
                           Actor otherBody, ServerPlayer player, Craft craft) {

        private static Village village(GameTestHelper helper, String name, BlockPos at) {
            var level = helper.getLevel();
            var village = Village.found(new VillageId(UUID.randomUUID()),
                    VillageSite.at(SettlementScanner.position(helper.absolutePos(at)), Landscape.PLAINS), name, level.getSeed(),
                    level.getGameTime());
            village.census().arrive(village.day());
            village.stockpile().deposit(com.devscafe.citymustgrow.api.ResourceId.parse("bread"), 64);
            village.stockpile().deposit(EMERALD, TREASURY);
            villages(helper).save(village);
            garrisoned(helper, village);
            return village;
        }

        private static Actor smith(GameTestHelper helper, Village village, InhabitantId person, BlockPos at) {
            var actor = GameTestSupport.townsfolk(helper, at);
            actor.setNoAi(true);
            trade(actor, VillagerProfession.WEAPONSMITH, 3);
            village.census().bind(person, actor.getUUID());
            villages(helper).save(village);
            return actor;
        }

        static Fixture create(GameTestHelper helper, String name) {
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
            var home = village(helper, "Vila do Mestre", AT);
            var away = village(helper, "Vila de Longe", AT.offset(-6, 0, 0));
            var master = home.census().livingPeople().getFirst().id();
            var other = away.census().livingPeople().getFirst().id();
            var masterBody = smith(helper, home, master, AT.offset(2, 0, 0));
            var otherBody = smith(helper, away, other, AT.offset(-2, 0, 0));
            var player = connectPlayer(helper, name);
            var at = helper.absolutePos(AT.above());
            player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            // The hand is the last slot of the bar, so what is put in it never lands on what the player was given.
            player.getInventory().setSelectedSlot(8);
            return new Fixture(helper, home, away, master, other, masterBody, otherBody, player, Crafts.craft(SmithsCraft.ID).orElseThrow());
        }

        /** Opens {@code body}'s card, as a sneaking use on a smith does (a plain one opens his stall); what it shows of the craft. */
        List<QuestView> card(Actor body) {
            player.setShiftKeyDown(true);
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(body, true, InteractionHand.MAIN_HAND));
            // The village's own missions may sit on the same tab: only the craft's are looked at here.
            return CityMustGrow.running().orElseThrow().cards().showing(player).map(card -> card.quests()).orElse(List.of()).stream()
                    .filter(view -> view.origin().startsWith(ApprenticeCards.ORIGIN)).toList();
        }

        /** Opens {@code body}'s stall, as a plain use does; the emeralds each offer asks. */
        List<Integer> stall(Actor body) {
            player.setShiftKeyDown(false);
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(body, false, InteractionHand.MAIN_HAND));
            var asked = player.containerMenu instanceof com.devscafe.citymustgrow.protocol.TradeMenu trade
                    ? trade.getOffers().stream().map(offer -> offer.getCostA().getCount()).toList() : List.<Integer>of();
            player.closeContainer();
            return asked;
        }

        /** Opens {@code body}'s card and sends what one of its buttons sends. */
        void act(Actor body, QuestAct.Action action, long quest, String key) {
            card(body);
            CityMustGrow.running().orElseThrow().onQuestAct(player, new QuestAct(action, body.getId(), quest, key));
        }

        void choose(String key) {
            act(masterBody, QuestAct.Action.CHOOSE, ApprenticeCards.CHAPTER, key);
        }

        void ask(Actor body) {
            act(body, QuestAct.Action.ACCEPT, 0, ApprenticeCards.ORIGIN + SmithsCraft.ID);
        }

        /** What {@code body} says first when the player opens their card, as a smith to a smith; empty for no greeting. */
        String greeting(Actor body, InhabitantId person) {
            return ApprenticeCards.greeting(player, helper.getLevel(), (body == masterBody ? home : away).census().find(person).orElseThrow(), body)
                    .map(line -> line.key()).orElse("");
        }

        Ledger ledger() {
            return Apprentices.ledger(helper.getLevel(), player.getUUID());
        }

        Apprenticeship now() {
            return ledger().current().orElseThrow();
        }

        /** Puts the player at {@code chapter} under the master, with {@code progress} made. */
        void at(String chapter, Map<String, Integer> progress, long since) {
            int index = craft.chapters().stream().map(each -> each.id()).toList().indexOf(chapter);
            Apprentices.data(helper.getLevel()).put(player.getUUID(), new Ledger(Optional.of(new Apprenticeship(SmithsCraft.ID,
                    master.value().toString(), home.id().value().toString(), index, progress, since, since, false, Map.of(), List.of())),
                    Map.of(SmithsCraft.ID, craft.rankAt(index)), 0));
        }

        int relation() {
            return VillagerSocial.social(helper.getLevel()).of(home.id()).of(master, player.getUUID()).value();
        }

        int honesty() {
            return VillagerSocial.social(helper.getLevel()).conduct(player.getUUID()).honesty();
        }

        /** The emeralds in the chest of {@code village}, read from the save as the card does. */
        long treasury(Village village) {
            return villages(helper).find(village.id()).orElseThrow().stockpile().amount(EMERALD);
        }

        /** A weapon of the player's own making (or of {@code maker}'s) put in their main hand. */
        void hold(String family, String material, String quality, String maker) {
            player.setItemInHand(InteractionHand.MAIN_HAND, WeaponItem.stack(Armouries.current().sample(family, material, quality, 0)
                    .orElseThrow().madeBy(maker)).orElseThrow());
        }

        int emeralds() {
            return player.getInventory().countItem(Items.EMERALD);
        }

        int books() {
            return player.getInventory().countItem(GuideBookItem.get());
        }

        List<String> choices() {
            return card(masterBody).stream().filter(view -> view.id() == ApprenticeCards.CHAPTER)
                    .flatMap(view -> view.choices().stream()).map(QuestView.Choice::key).toList();
        }

        void close() {
            Apprentices.data(helper.getLevel()).put(player.getUUID(), Ledger.EMPTY);
            helper.getLevel().getServer().getPlayerList().remove(player);
            masterBody.discard();
            otherBody.discard();
            var racks = com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(helper.getLevel());
            racks.forget(home.id());
            racks.forget(away.id());
            villages(helper).remove(home.id());
            villages(helper).remove(away.id());
        }
    }

    /**
     * A smith's card offers the craft; taking the offer is being taken on, with the book, once; the
     * card then shows the chapter and what may be done about it, and the journal the goals and the
     * whole path. Leaving is asked twice, costs the master's regard and some days.
     */
    static void aPlayerIsTakenOnAtTheMastersCardAndLeavesBySayingItTwice(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Candidato");
        try {
            var mod = CityMustGrow.running().orElseThrow();
            var offered = fixture.card(fixture.masterBody());
            helper.assertTrue(offered.size() == 1 && offered.getFirst().state() == QuestView.State.OFFERED
                    && offered.getFirst().origin().equals("apprentice:smith"), "a smith's card should offer the craft: " + offered);
            fixture.ask(fixture.masterBody());
            helper.assertTrue(fixture.ledger().bound() && fixture.now().master().equals(fixture.master().value().toString())
                    && fixture.now().village().equals(fixture.home().id().value().toString()) && fixture.books() == 1,
                    "taking the offer should bind the player to that master and hand the book: " + fixture.ledger() + ", books " + fixture.books());
            var chapter = fixture.card(fixture.masterBody());
            helper.assertTrue(chapter.size() == 1 && chapter.getFirst().id() == ApprenticeCards.CHAPTER
                    && chapter.getFirst().steps().size() == 2 && chapter.getFirst().days() == ApprenticeCards.NO_HURRY
                    && fixture.choices().equals(List.of("hear", "abandon")), "the master's card should show the chapter: " + chapter);
            fixture.choose("report");
            helper.assertTrue(fixture.now().chapter() == 0, "nothing done, nothing ends");
            helper.assertFalse(ApprenticeCards.sells(fixture.player(), fixture.craft()), "an apprentice does not sell to the armoury");

            // The book lost: only now does the master sell another, for an emerald.
            helper.assertFalse(ApprenticeCards.lacksBook(fixture.player(), fixture.craft()), "with the book in hand none is sold");
            fixture.player().getInventory().clearContent();
            helper.assertTrue(fixture.choices().equals(List.of("book", "hear", "abandon")), "a lost book can be bought again: " + fixture.choices());
            fixture.choose("book");
            helper.assertTrue(fixture.books() == 0, "not without an emerald");
            fixture.player().getInventory().add(new ItemStack(Items.EMERALD, 2));
            fixture.choose("book");
            helper.assertTrue(fixture.books() == 1 && fixture.emeralds() == 2 - com.devscafe.citymustgrow.common.smith.SmithWares.GUIDE_PRICE
                    && !fixture.choices().contains("book"), "an emerald buys the book back: books " + fixture.books() + ", emeralds " + fixture.emeralds());
            fixture.player().getInventory().clearContent();
            fixture.player().getInventory().add(GuideBookItem.stack(fixture.craft().book()));

            // Another smith, while the master lives, offers and refuses.
            fixture.ask(fixture.otherBody());
            helper.assertTrue(fixture.now().master().equals(fixture.master().value().toString()), "another smith does not take a living master's apprentice");

            var journal = mod.journal(fixture.player(), helper.getLevel()).quests();
            helper.assertTrue(journal.size() >= 2 && journal.get(0).id() == ApprenticeCards.CHAPTER && journal.get(1).id() == ApprenticeCards.PATH
                    && journal.get(1).steps().size() == fixture.craft().chapters().size()
                    && journal.get(1).steps().stream().noneMatch(QuestView.Step::done) && journal.get(1).steps().getFirst().required(),
                    "the journal should show the chapter and the path: " + journal);

            // Leaving: asked twice.
            int regard = fixture.relation();
            fixture.choose("abandon");
            helper.assertTrue(fixture.ledger().bound() && fixture.choices().equals(List.of("stay", "abandon_sure")), "leaving is asked twice: " + fixture.choices());
            fixture.choose("stay");
            helper.assertTrue(fixture.ledger().bound() && fixture.choices().contains("abandon"), "staying keeps the apprenticeship");
            fixture.choose("abandon_sure");
            helper.assertTrue(fixture.ledger().bound(), "never without being asked first");
            fixture.choose("abandon");
            fixture.choose("abandon_sure");
            helper.assertTrue(!fixture.ledger().bound() && fixture.ledger().rank(SmithsCraft.ID) == Rank.APPRENTICE
                    && fixture.relation() == regard - fixture.craft().abandonStanding()
                    && fixture.ledger().freeFrom() == Quests.today(helper.getLevel()) + fixture.craft().abandonDays(),
                    "leaving should cost regard and days: " + fixture.ledger() + ", regard " + regard + " to " + fixture.relation());
            fixture.ask(fixture.masterBody());
            helper.assertTrue(!fixture.ledger().bound() && fixture.books() == 1, "too soon after leaving nobody is taken on");

            // Switched off, the card offers nothing.
            var wired = Apprentices.enabledBy(() -> false);
            List<QuestView> off;
            try {
                off = fixture.card(fixture.masterBody());
            } finally {
                Apprentices.enabledBy(wired);
            }
            helper.assertTrue(off.isEmpty(), "with apprenticeships off the card offers no craft: " + off);
        } finally {
            fixture.close();
        }
        helper.succeed();
    }

    /**
     * The journeyman's road, the order and the masterpiece at the cards: the word with a smith of
     * another village counts, or the road is done at home when the player says there is none; the
     * order's days run out and it begins again; each way of settling it moves honesty, the master's
     * regard and the purse; the masterpiece is handed in and judged, and gives the profession. A
     * master who dies leaves his apprentice to another smith, at the same chapter.
     */
    static void theRoadTheOrderAndTheMasterpieceAreSettledAtTheCards(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Oficial");
        var level = helper.getLevel();
        try {
            long today = Quests.today(level);
            // The road: with another village in the world it asks for its smith, whose card has the word.
            fixture.at("spear", Map.of("assemble", 1, "armoury", 1), today);
            helper.assertTrue(fixture.greeting(fixture.masterBody(), fixture.master()).isEmpty(), "an apprentice is not greeted as a smith");
            var plain = fixture.stall(fixture.otherBody());
            helper.assertTrue(!plain.isEmpty(), "a weaponsmith's plain use should open his stall");
            helper.assertTrue(fixture.choices().contains("report"), "a chapter done offers to report: " + fixture.choices());
            fixture.choose("report");
            helper.assertTrue(fixture.ledger().rank(SmithsCraft.ID) == Rank.JOURNEYMAN && !fixture.now().without()
                    && fixture.emeralds() == 4, "the spear should make a journeyman on the road, paid 4: " + fixture.ledger());
            helper.assertTrue(CityMustGrow.running().orElseThrow().sheetView(fixture.player()).stats().getFirst()
                    .equals(new com.devscafe.citymustgrow.protocol.PlayerSheetView.Stat("craft.smith", Rank.JOURNEYMAN.ordinal())),
                    "the sheet should show the rank: " + CityMustGrow.running().orElseThrow().sheetView(fixture.player()).stats());
            helper.assertTrue(fixture.treasury(fixture.home()) == TREASURY - 4, "the chapter's emeralds come out of the village's chest: "
                    + fixture.treasury(fixture.home()));

            // The armoury buys a journeyman's own work, from the village's emeralds, while it has a use for it.
            String name = fixture.player().getGameProfile().name();
            var racks = com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(level);
            helper.assertTrue(fixture.choices().contains("sell") && fixture.card(fixture.otherBody()).stream()
                    .anyMatch(view -> view.id() == ApprenticeCards.ARMOURY), "a journeyman may sell at his master's and at any smith's: " + fixture.choices());
            fixture.hold("spear", "wrought_iron", "balanced", "Outro");
            fixture.choose("sell");
            helper.assertTrue(!fixture.player().getMainHandItem().isEmpty() && racks.weapons(fixture.home().id()).isEmpty(), "another's work is not bought");
            fixture.hold("spear", "wrought_iron", "rusty", name);
            fixture.choose("sell");
            helper.assertTrue(!fixture.player().getMainHandItem().isEmpty(), "nor work below common");
            fixture.hold("spear", "wrought_iron", "balanced", name);
            fixture.choose("sell");
            helper.assertTrue(fixture.player().getMainHandItem().isEmpty() && fixture.emeralds() == 4 + 4 && racks.weapons(fixture.home().id()).size() == 1
                    && fixture.treasury(fixture.home()) == TREASURY - 8, "a balanced iron spear is bought for 4 of the village's emeralds: purse "
                    + fixture.emeralds() + ", chest " + fixture.treasury(fixture.home()) + ", racks " + racks.weapons(fixture.home().id()).size());
            // At the other village's smith: its chest is emptied, and it cannot pay.
            var away = villages(helper).find(fixture.away().id()).orElseThrow();
            away.stockpile().withdrawUpTo(EMERALD, TREASURY);
            villages(helper).save(away);
            fixture.hold("arming_sword", "steel", "balanced", name);
            fixture.act(fixture.otherBody(), QuestAct.Action.CHOOSE, ApprenticeCards.ARMOURY, "sell");
            helper.assertTrue(!fixture.player().getMainHandItem().isEmpty() && racks.weapons(fixture.away().id()).isEmpty() && fixture.emeralds() == 8,
                    "a village that cannot pay does not buy");
            away.stockpile().deposit(EMERALD, TREASURY);
            villages(helper).save(away);
            fixture.act(fixture.otherBody(), QuestAct.Action.CHOOSE, ApprenticeCards.ARMOURY, "sell");
            helper.assertTrue(fixture.player().getMainHandItem().isEmpty() && fixture.emeralds() == 8 + 12 && fixture.treasury(fixture.away()) == TREASURY - 12,
                    "a balanced steel sword is worth 12: purse " + fixture.emeralds() + ", chest " + fixture.treasury(fixture.away()));
            // With the racks full and no soldier waiting, nothing more is bought.
            fixture.hold("spear", "wrought_iron", "balanced", name);
            fixture.choose("sell");
            helper.assertTrue(fixture.player().getMainHandItem().isEmpty() && racks.weapons(fixture.home().id()).size() == 2, "the second fills the stock for sale");
            fixture.hold("spear", "wrought_iron", "balanced", name);
            fixture.choose("sell");
            helper.assertTrue(!fixture.player().getMainHandItem().isEmpty() && racks.weapons(fixture.home().id()).size() == 2
                    && fixture.emeralds() == 8 + 12 + 4, "with no demand the armoury does not buy: racks " + racks.weapons(fixture.home().id()).size()
                    + ", purse " + fixture.emeralds());
            fixture.player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            fixture.player().getInventory().clearContent();
            racks.forget(fixture.home().id());
            racks.forget(fixture.away().id());

            helper.assertTrue(fixture.greeting(fixture.masterBody(), fixture.master()).endsWith("smith.greet.journeyman")
                    && fixture.greeting(fixture.otherBody(), fixture.other()).isEmpty(), "a journeyman is greeted by his own master, and by no other: "
                    + fixture.greeting(fixture.masterBody(), fixture.master()) + " / " + fixture.greeting(fixture.otherBody(), fixture.other()));
            helper.assertTrue(fixture.stall(fixture.otherBody()).equals(plain.stream().map(price -> SmithsCraft.price(price, Rank.JOURNEYMAN)).toList())
                    && !fixture.stall(fixture.otherBody()).equals(plain), "a journeyman pays a colleague's price: " + plain + " to "
                    + fixture.stall(fixture.otherBody()));
            var word = fixture.card(fixture.otherBody());
            helper.assertTrue(word.size() == 2 && word.getFirst().id() == ApprenticeCards.OTHER_MASTER && word.getFirst().asksHere(),
                    "the other village's smith should have the word the journeyman came for: " + word);
            fixture.act(fixture.otherBody(), QuestAct.Action.ASK, ApprenticeCards.OTHER_MASTER, "");
            helper.assertTrue(fixture.now().progress("letter") == 1, "the word with the other master should count: " + fixture.now().progress());
            helper.assertTrue(fixture.choices().contains("no_road"), "the master can still be told there is no road");
            fixture.choose("no_road");
            helper.assertTrue(fixture.now().without() && Apprenticeships.goals(fixture.craft(), fixture.now()).stream().map(Goal::id).toList()
                    .equals(List.of("steel", "steel_head")), "told there is no road, the master sets the task at home");
            helper.assertTrue(ApprenticeCards.anotherVillage(level.getServer(), fixture.home().id().value().toString())
                    && !ApprenticeCards.masterGone(level.getServer(), fixture.now(), fixture.craft()), "the world has another village, and the master is there");

            // The order: out of days it begins again.
            fixture.at("order", Map.of("spears", 1), today - 7);
            helper.assertTrue(Apprentices.daily(fixture.player()) && fixture.now().progress("spears") == 0 && fixture.now().chapterSince() == today,
                    "an order out of days should begin again: " + fixture.now());
            helper.assertFalse(Apprentices.daily(fixture.player()), "and only once");

            // The order settled for the traveller, then (again) for the garrison.
            fixture.at("order", Map.of("spears", 2), today);
            int purse = fixture.emeralds();
            int regard = fixture.relation();
            int honesty = fixture.honesty();
            helper.assertTrue(fixture.choices().containsAll(List.of("choose:garrison", "choose:traveller")) && !fixture.choices().contains("report"),
                    "the order is settled by one of its ways: " + fixture.choices());
            fixture.choose("choose:traveller");
            helper.assertTrue(fixture.now().chapter() == 9 && fixture.emeralds() == purse + 18 && fixture.relation() == regard - 4
                    && fixture.honesty() == honesty - 6, "selling to the traveller pays and costs: emeralds " + purse + " to " + fixture.emeralds()
                    + ", regard " + regard + " to " + fixture.relation() + ", honesty " + honesty + " to " + fixture.honesty());
            fixture.at("order", Map.of("spears", 2), today);
            fixture.choose("choose:garrison");
            helper.assertTrue(fixture.emeralds() == purse + 24 && fixture.relation() == regard && fixture.honesty() == honesty - 2,
                    "keeping the word pays less and is thought well of: emeralds " + fixture.emeralds() + ", regard " + fixture.relation()
                            + ", honesty " + fixture.honesty());

            // The master dies: another smith takes the apprentice over, at the same chapter.
            fixture.ask(fixture.otherBody());
            helper.assertTrue(fixture.now().master().equals(fixture.master().value().toString()), "while the master lives, no");
            fixture.home().census().die(fixture.master(), fixture.home().day());
            villages(helper).save(fixture.home());
            helper.assertTrue(ApprenticeCards.masterGone(level.getServer(), fixture.now(), fixture.craft()), "a dead master is gone");
            fixture.ask(fixture.otherBody());
            helper.assertTrue(fixture.now().master().equals(fixture.other().value().toString()) && fixture.now().chapter() == 9
                    && fixture.now().village().equals(fixture.away().id().value().toString()), "another smith takes over at the same chapter: " + fixture.now());

            // The masterpiece, at the new master's card: iron is handed back, steel of one's own is taken, and judged.
            var armoury = Armouries.current();
            fixture.player().setItemInHand(InteractionHand.MAIN_HAND, WeaponItem.stack(armoury.sample("arming_sword", "wrought_iron", "balanced", 0)
                    .orElseThrow().madeBy(name)).orElseThrow());
            fixture.act(fixture.otherBody(), QuestAct.Action.CHOOSE, ApprenticeCards.CHAPTER, "show");
            helper.assertTrue(!fixture.player().getMainHandItem().isEmpty() && fixture.now().remarked().contains("masterpiece/iron"),
                    "an iron sword is handed back with a word: " + fixture.now().remarked());
            fixture.player().setItemInHand(InteractionHand.MAIN_HAND, WeaponItem.stack(armoury.sample("arming_sword", "steel", "balanced", 0)
                    .orElseThrow().madeBy(name)).orElseThrow());
            fixture.act(fixture.otherBody(), QuestAct.Action.CHOOSE, ApprenticeCards.CHAPTER, "show");
            helper.assertTrue(fixture.player().getMainHandItem().isEmpty(), "a steel sword of one's own is taken");
            fixture.act(fixture.otherBody(), QuestAct.Action.CHOOSE, ApprenticeCards.CHAPTER, "report");
            helper.assertTrue(fixture.ledger().mastered(SmithsCraft.ID) && !fixture.ledger().bound(), "the masterpiece gives the profession: " + fixture.ledger());
            helper.assertTrue(fixture.greeting(fixture.otherBody(), fixture.other()).endsWith("smith.greet.master"),
                    "a master is a colleague to any smith: " + fixture.greeting(fixture.otherBody(), fixture.other()));
            helper.assertTrue(fixture.stall(fixture.otherBody()).equals(plain.stream().map(price -> SmithsCraft.price(price, Rank.MASTER)).toList()),
                    "a master pays less still: " + fixture.stall(fixture.otherBody()));
            var path = CityMustGrow.running().orElseThrow().journal(fixture.player(), level).quests().getFirst();
            helper.assertTrue(path.id() == ApprenticeCards.PATH && path.state() == QuestView.State.DONE
                    && path.steps().stream().allMatch(QuestView.Step::done), "the journal keeps the path done: " + path);
            fixture.player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        } finally {
            fixture.close();
        }
        helper.succeed();
    }
}
