package com.devscafe.citymustgrow.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class VillagePayloadsTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void a_village_status_survives_the_wire() {
        var status = new VillageStatus(true, "Pedra Alta", 3, true, 3);
        var buffer = buffer();

        VillageStatus.CODEC.encode(buffer, status);

        assertThat(VillageStatus.CODEC.decode(buffer)).isEqualTo(status);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(VillageStatus.OUTSIDE.inside()).isFalse();
    }

    @Test
    void a_village_book_survives_the_wire_with_every_section() {
        var book = new VillageBook("Pedra Alta", 12, 2, 6, 41, 8, 10, 37,
                List.of(new VillageBook.Goal("population >= 8", "population", 8, 8, true),
                        new VillageBook.Goal("built.citymustgrow:farm >= 2", "built.citymustgrow:farm", 1, 2, false),
                        new VillageBook.Goal("food_days >= 3 or homes > 20", "", 0, 0, false)),
                List.of(new VillageBook.Pressure("citymustgrow:shelter", 34, "citymustgrow:house", true),
                        new VillageBook.Pressure("citymustgrow:security", 20, "", false),
                        new VillageBook.Pressure("citymustgrow:light", 18, "", false, List.of("citymustgrow:lamps"))),
                List.of(new VillageBook.Branch("citymustgrow:town_hall", 1, 1), new VillageBook.Branch("citymustgrow:market", 3, 0),
                        new VillageBook.Branch("citymustgrow:improved_house", 3, 2, "citymustgrow:house")),
                List.of(new VillageBook.Count("minecraft:farmer", 3), new VillageBook.Count("citymustgrow:woodcutter", 2)),
                List.of(new VillageBook.Count("minecraft:bread", 64), new VillageBook.Count("minecraft:oak_log", 20)),
                List.of("citymustgrow:town_hall", "citymustgrow:house"),
                List.of(new VillageBook.Count("#minecraft:logs", 40)),
                "citymustgrow:house", 55, new VillageBook.Defense(2, 1, false, 0, 3, true, new VillageBook.Lately(9, 4, 1, 2)),
                List.of(new VillageBook.Neighbour("Vale Fundo", 180, 4, true)), 1,
                List.of(new VillageBook.Event(11, "level_up", 2), new VillageBook.Event(4, "rationing_begins", 8)));
        var buffer = buffer();

        VillageBook.CODEC.encode(buffer, book);

        assertThat(VillageBook.CODEC.decode(buffer)).isEqualTo(book);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(book.canRise()).isTrue();
        assertThat(book.goals()).extracting(VillageBook.Goal::counted).containsExactly(true, true, false);
        assertThat(book.pressures()).extracting(VillageBook.Pressure::answered).containsExactly(true, false, false);
        assertThat(book.defense().lately().quiet()).isFalse();
        assertThat(new VillageBook.Defense(0, 0, false, 0, 0, false).lately().quiet()).isTrue();
    }

    @Test
    void an_empty_book_survives_the_wire_too() {
        var book = new VillageBook("Ermo", 0, 6, 6, 0, 0, 0, 0, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(0, 0, false, 0, 0, false), List.of(), 0, List.of());
        var buffer = buffer();

        VillageBook.CODEC.encode(buffer, book);

        assertThat(VillageBook.CODEC.decode(buffer)).isEqualTo(book);
        assertThat(book.canRise()).isFalse();
    }

    @Test
    void a_list_claiming_to_be_huge_is_refused_before_anything_is_allocated() {
        var buffer = buffer();
        buffer.writeVarInt(Wire.MAX_LIST + 1);

        assertThatThrownBy(() -> Wire.readList(buffer, VillageBook.Count.CODEC)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_market_offer_survives_the_wire() {
        var offer = new MarketOffer(true, "Pedra Alta", "minecraft:farmer", new MarketOffer.Anchor(1.5, 64, -3.5, 8), 500, 250,
                12, List.of(new MarketOffer.Good("minecraft:bread", 400, 3, 170, 3, 1, 64, 12, MarketOffer.Mood.WANTED, true, 300,
                                MarketOffer.Interest.FOOD, 250, 200, 340, 64),
                        new MarketOffer.Good("minecraft:iron_ingot", 0, 0, 250, 1, 0, 0, 0, MarketOffer.Mood.SCARCE, false, 0,
                                MarketOffer.Interest.RARE, 167, 250, 32, 32)),
                new MarketOffer.Notice("citymustgrow.market.sold", "minecraft:iron_ingot", 640, 160));
        var buffer = buffer();

        MarketOffer.CODEC.encode(buffer, offer);

        assertThat(MarketOffer.CODEC.decode(buffer)).isEqualTo(offer);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(offer.anchor().reaches(1.5, 64, 4)).isTrue();
        assertThat(offer.anchor().reaches(1.5, 64, 5)).isFalse();
    }

    @Test
    void a_closed_market_and_an_order_survive_the_wire() {
        var buffer = buffer();
        MarketOffer.CODEC.encode(buffer, MarketOffer.CLOSED);
        assertThat(MarketOffer.CODEC.decode(buffer)).isEqualTo(MarketOffer.CLOSED);

        var order = new MarketOrder("minecraft:bread", false, MarketOrder.MAX_STACKS);
        MarketOrder.CODEC.encode(buffer, order);
        assertThat(MarketOrder.CODEC.decode(buffer)).isEqualTo(order);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void the_book_request_carries_nothing_and_every_channel_is_versioned() {
        var buffer = buffer();

        VillageSummaryRequest.CODEC.encode(buffer, VillageSummaryRequest.INSTANCE);

        assertThat(buffer.readableBytes()).isZero();
        assertThat(List.of(VillageStatus.TYPE.id(), VillageBook.TYPE.id(), VillageSummaryRequest.TYPE.id(),
                        MarketOffer.TYPE.id(), MarketOrder.TYPE.id(), MarketClose.TYPE.id(), BuildZones.TYPE.id(),
                        BuildZonesWatch.TYPE.id()))
                .allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
    }

    @Test
    void build_zones_and_their_switch_survive_the_wire() {
        var buffer = buffer();
        var edge = java.util.stream.IntStream.range(0, 700)
                .mapToObj(i -> new BuildZones.Edge(10 + i % 257 - 128, -20 + (i * 7) % 257 - 128))
                .toList();
        var zones = new BuildZones(true, 10, 64, -20, edge, List.of(
                new BuildZones.Zone(BuildZones.Kind.UNDERWAY, 3, 64, 5, 9, 7),
                new BuildZones.Zone(BuildZones.Kind.PLOT, -12, 63, 0, 13, 13)));

        BuildZones.CODEC.encode(buffer, zones);
        BuildZones.CODEC.encode(buffer, BuildZones.NONE);
        BuildZonesWatch.CODEC.encode(buffer, new BuildZonesWatch(true));

        assertThat(BuildZones.CODEC.decode(buffer)).isEqualTo(zones);
        assertThat(BuildZones.CODEC.decode(buffer)).isEqualTo(BuildZones.NONE);
        assertThat(BuildZonesWatch.CODEC.decode(buffer)).isEqualTo(new BuildZonesWatch(true));
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void an_edge_column_far_from_the_center_is_not_sent() {
        var buffer = buffer();
        var zones = new BuildZones(true, 0, 64, 0, List.of(new BuildZones.Edge(40, -3),
                new BuildZones.Edge(BuildZones.MAX_REACH + 1, 0)), List.of());

        BuildZones.CODEC.encode(buffer, zones);

        assertThat(BuildZones.CODEC.decode(buffer).edge()).containsExactly(new BuildZones.Edge(40, -3));
    }

    @Test
    void a_village_book_carries_its_kingdom_and_whether_it_is_taking_a_building_down() {
        var book = new VillageBook("Pedra Alta", 12, 6, 6, 90, 52, 60, 370, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "citymustgrow:house", 40, new VillageBook.Defense(6, 0, false, 0, 3, true), List.of(), 0,
                List.of(new VillageBook.Event(30, "crowned", 3)), new VillageBook.Kingdom("Pedra Alta", true, 3), true);
        var buffer = buffer();

        VillageBook.CODEC.encode(buffer, book);

        assertThat(VillageBook.CODEC.decode(buffer)).isEqualTo(book);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(book.kingdom().exists()).isTrue();
        assertThat(VillageBook.Kingdom.NONE.exists()).isFalse();
        // A book written the old way is of no kingdom and takes nothing down.
        var plain = new VillageBook("Ermo", 0, 6, 6, 0, 0, 0, 0, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(0, 0, false, 0, 0, false), List.of(), 0, List.of());
        assertThat(plain.kingdom()).isEqualTo(VillageBook.Kingdom.NONE);
        assertThat(plain.demolishing()).isFalse();
        assertThat(plain.market()).isFalse();
    }

    @Test
    void a_village_book_says_how_the_village_fares_and_the_level_it_once_stood_at() {
        var plain = new VillageBook("Ermo", 0, 3, 6, 20, 4, 9, 0, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(0, 0, false, 0, 0, false), List.of(), 0, List.of());
        var fallen = plain.withFortune(new VillageBook.Fortune("diminished", 5)).withMarket(true);
        var buffer = buffer();

        VillageBook.CODEC.encode(buffer, fallen);

        assertThat(VillageBook.CODEC.decode(buffer)).isEqualTo(fallen);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(fallen.fortune()).isEqualTo(new VillageBook.Fortune("diminished", 5));
        assertThat(fallen.fallen()).isTrue();
        assertThat(plain.fortune().known()).isFalse();
        assertThat(plain.fallen()).isFalse();
        assertThat(plain.withFortune(new VillageBook.Fortune("stable", 3)).fallen()).isFalse();
    }

    @Test
    void a_book_opened_at_a_board_says_the_market_is_there() {
        var plain = new VillageBook("Ermo", 0, 6, 6, 0, 0, 0, 0, List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "", 0, new VillageBook.Defense(0, 0, false, 0, 0, false), List.of(), 0, List.of());
        var atBoard = plain.withMarket(true);
        var buffer = buffer();

        VillageBook.CODEC.encode(buffer, atBoard);

        assertThat(VillageBook.CODEC.decode(buffer)).isEqualTo(atBoard);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(atBoard.market()).isTrue();
        assertThat(atBoard.withMarket(false)).isEqualTo(plain);
    }

    @Test
    void a_face_is_one_of_the_men_or_one_of_the_women_of_its_outfit() {
        for (long n = 0; n < 200; n++) {
            var who = new java.util.UUID(n * 7919, n * 104729 + 3);
            assertThat(ActorView.look(who, ActorView.Sex.MAN, "farmer")).isBetween(0, ActorView.LOOKS / 2 - 1);
            assertThat(ActorView.look(who, ActorView.Sex.WOMAN, "farmer")).isBetween(ActorView.LOOKS / 2, ActorView.LOOKS - 1);
            assertThat(ActorView.look(who, ActorView.Sex.WOMAN, "troop/desert/militia"))
                    .isBetween(ActorView.TROOP_LOOKS / 2, ActorView.TROOP_LOOKS - 1);
            assertThat(ActorView.look(who, ActorView.Sex.UNKNOWN, "farmer")).as("unknown: as before")
                    .isEqualTo(ActorView.look(who, "farmer"));
        }
        assertThat(java.util.stream.LongStream.range(0, 200)
                .mapToObj(n -> ActorView.look(new java.util.UUID(n, n * 31), ActorView.Sex.WOMAN, "farmer")).distinct().count())
                .as("every woman of the outfit is worn by someone").isEqualTo(ActorView.LOOKS / 2);
        assertThat(ActorView.Sex.of(9)).isEqualTo(ActorView.Sex.UNKNOWN);
        assertThat(Face.NONE.shown()).isFalse();
    }

    @Test
    void a_census_and_a_garrison_survive_the_wire() {
        var anchor = new MarketOffer.Anchor(1.5, 64, -3.5, 8);
        var census = new CensusPanel("Ribeira Alegre", 9, 4, 3, 2, List.of(
                new CensusPanel.Person(42, "Violante Reis", "minecraft:farmer", false, 2, false, "work", true, 80,
                        new Face("farmer", new java.util.UUID(1, 2), ActorView.Sex.WOMAN)),
                new CensusPanel.Person(-1, "Duarte Pereira", "citymustgrow:guard", true, 0, false, "", false, 100)), anchor);
        var garrison = new GarrisonPanel("Ribeira Alegre", 4, 9, true, List.of(
                new GarrisonPanel.Guard(43, "Rui Reis", "citymustgrow:archer", false, "post", "minecraft:bow", 5, 60)
                        .withFace(new Face("archer", new java.util.UUID(7, 8), ActorView.Sex.MAN)),
                new GarrisonPanel.Guard(-1, "Ana Lopes", "citymustgrow:guard", true, "", "", 0, 100),
                new GarrisonPanel.Guard(44, "Brás Lopes", "citymustgrow:troop/desert/militia", false, "round", "minecraft:stone_spear",
                        3, 100, 2, 85, 80, List.of("citymustgrow:troop/desert/footman", "citymustgrow:troop/desert/spearman"),
                        "citymustgrow:troop/desert/spearman")),
                1, List.of(new VillageBook.Count("minecraft:zombie", 3)), new VillageBook.Lately(4, 2, 0, 1), anchor,
                List.of(new GarrisonPanel.Recruit("citymustgrow:guard", 6), new GarrisonPanel.Recruit("citymustgrow:archer", 10)));
        var buffer = buffer();

        CensusRequest.CODEC.encode(buffer, CensusRequest.INSTANCE);
        CensusPanel.CODEC.encode(buffer, census);
        GarrisonPanel.CODEC.encode(buffer, garrison);
        var choice = new GarrisonBranch(44, "citymustgrow:troop/desert/footman");
        GarrisonBranch.CODEC.encode(buffer, choice);
        GarrisonBranch.CODEC.encode(buffer, new GarrisonBranch(44, ""));
        var hire = new GarrisonHire("citymustgrow:archer");
        GarrisonHire.CODEC.encode(buffer, hire);

        assertThat(CensusRequest.CODEC.decode(buffer)).isEqualTo(CensusRequest.INSTANCE);
        assertThat(CensusPanel.CODEC.decode(buffer)).isEqualTo(census);
        assertThat(GarrisonPanel.CODEC.decode(buffer)).isEqualTo(garrison);
        assertThat(GarrisonBranch.CODEC.decode(buffer)).isEqualTo(choice);
        assertThat(GarrisonBranch.CODEC.decode(buffer).branch()).as("the village chooses").isEmpty();
        assertThat(GarrisonHire.CODEC.decode(buffer)).isEqualTo(hire);
        assertThat(buffer.readableBytes()).isZero();
        assertThat(census.freeBeds()).isEqualTo(7);
        assertThat(garrison.serving()).isEqualTo(2);
        assertThat(garrison.readiness()).as("two of four, at 60%% and 100%%").isEqualTo(40);
        assertThat(garrison.guards().get(2).ready()).as("85 of 80 xp").isTrue();
        assertThat(garrison.guards().get(0).ready()).as("of no troop").isFalse();
    }

    @Test
    void an_apprenticeship_travels_as_a_mission_with_an_id_below_zero_and_no_days_to_keep() {
        var title = new Spoken("citymustgrow.apprentice.smith.bloom.title", "", List.of());
        var goal = new Spoken("citymustgrow.apprentice.smith.bloom.goal.pump", "", List.of(new Spoken.Part(Spoken.Kind.NUMBER, "", 3),
                new Spoken.Part(Spoken.Kind.NUMBER, "", 8)));
        var chapter = new QuestView(-7001, "apprentice:smith", title, title, "Ribeira Alegre", "Rui Ferro",
                List.of(new QuestView.Step(goal, false, true, false)),
                List.of(new QuestView.Choice("choose:garrison", title), new QuestView.Choice("abandon", title)), -1,
                QuestView.State.ACTIVE, QuestView.NOTHING);
        var offer = new QuestView(0, "apprentice:smith", title, title, "Ribeira Alegre", "Rui Ferro", List.of(), List.of(), -1,
                QuestView.State.OFFERED, QuestView.NOTHING);
        var journal = new QuestList(QuestList.Kind.JOURNAL, "", List.of(chapter, offer));
        var acts = List.of(new QuestAct(QuestAct.Action.ACCEPT, 42, 0, "apprentice:smith"),
                new QuestAct(QuestAct.Action.CHOOSE, 42, -7001, "choose:garrison"), new QuestAct(QuestAct.Action.ASK, 42, -7003, ""));
        var buffer = buffer();

        QuestList.CODEC.encode(buffer, journal);
        acts.forEach(act -> QuestAct.CODEC.encode(buffer, act));

        assertThat(QuestList.CODEC.decode(buffer)).isEqualTo(journal);
        acts.forEach(act -> assertThat(QuestAct.CODEC.decode(buffer)).isEqualTo(act));
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void missions_on_a_card_on_the_board_in_the_journal_and_what_is_done_with_them_survive_the_wire() {
        var line = new Spoken("citymustgrow.quest.rivals.title", "", List.of(new Spoken.Part(Spoken.Kind.TEXT, "Ana", 0),
                new Spoken.Part(Spoken.Kind.TEXT, "Rui", 0)));
        var quest = new QuestView(7, "rivals:a:b", line, line, "Ribeira Alegre", "Ana Reis",
                List.of(new QuestView.Step(line, true, true, false), new QuestView.Step(line, false, false, true)),
                List.of(new QuestView.Choice("side_giver", line)), 3, QuestView.State.ACTIVE, QuestView.NOTHING);
        var card = new VillagerCard(42, "Violante Reis", "Ribeira Alegre", "minecraft:farmer", 1, false, false, "", "", List.of(),
                0, "work", true, false, new MarketOffer.Anchor(0, 64, 0, 8), true, 0, "neutral", false, "shy", List.of(quest),
                new Face("farmer", new java.util.UUID(3, 4), ActorView.Sex.WOMAN));
        var journal = new QuestList(QuestList.Kind.JOURNAL, "", List.of(quest, quest));
        var acts = List.of(new QuestAct(QuestAct.Action.CHOOSE, 42, 7, "side_giver"), QuestAct.journal(), QuestAct.board());
        var buffer = buffer();

        VillagerCard.CODEC.encode(buffer, card);
        QuestList.CODEC.encode(buffer, journal);
        acts.forEach(act -> QuestAct.CODEC.encode(buffer, act));

        assertThat(VillagerCard.CODEC.decode(buffer)).isEqualTo(card);
        assertThat(QuestList.CODEC.decode(buffer)).isEqualTo(journal);
        acts.forEach(act -> assertThat(QuestAct.CODEC.decode(buffer)).isEqualTo(act));
        assertThat(buffer.readableBytes()).isZero();
        assertThat(quest.asksHere()).as("the second step waits on the card's person").isTrue();
        assertThat(List.of(QuestList.TYPE.id(), QuestAct.TYPE.id())).allMatch(id -> id.getPath().endsWith("/v" + ProtocolVersion.CURRENT));
    }

    @Test
    void a_villagers_card_and_what_is_asked_of_them_survive_the_wire() {
        var card = new VillagerCard(42, "Violante Reis", "Ribeira Alegre", "citymustgrow:guard", 0, false, true,
                "minecraft:farmer", "Duarte Pereira", List.of("Ana Reis", "Rui Reis"), 2, "serve", true, false,
                new MarketOffer.Anchor(1.5, 64, -3.5, 8), true, -23, "wary", true, "gruff", List.of(), Face.NONE);
        var ask = new VillagerAsk(42, VillagerAsk.What.REQUESTS);
        var gift = new VillagerAsk(42, VillagerAsk.What.GIFT);
        var buffer = buffer();

        VillagerCard.CODEC.encode(buffer, card);
        VillagerAsk.CODEC.encode(buffer, ask);
        VillagerAsk.CODEC.encode(buffer, gift);

        assertThat(VillagerCard.CODEC.decode(buffer)).isEqualTo(card);
        assertThat(VillagerAsk.CODEC.decode(buffer)).isEqualTo(ask);
        assertThat(VillagerAsk.CODEC.decode(buffer)).isEqualTo(gift);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void what_a_villager_says_survives_the_wire() {
        var says = new VillagerSays(42, new Spoken("citymustgrow.talk.work.minecraft.farmer", "citymustgrow.talk.work.generic",
                List.of(new Spoken.Part(Spoken.Kind.JOB, "minecraft:farmer", 0), new Spoken.Part(Spoken.Kind.NUMBER, "", 3),
                        new Spoken.Part(Spoken.Kind.CHRONICLE, "born", 2))), 17, "friendly");
        var buffer = buffer();

        VillagerSays.CODEC.encode(buffer, says);

        assertThat(VillagerSays.CODEC.decode(buffer)).isEqualTo(says);
        assertThat(buffer.readableBytes()).isZero();
    }

    @Test
    void a_line_says_only_so_much() {
        var part = new Spoken.Part(Spoken.Kind.TEXT, "a", 0);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new Spoken("k", "", java.util.Collections.nCopies(9, part)))
                .isInstanceOf(IllegalArgumentException.class);
        var buffer = buffer();
        buffer.writeVarInt(Spoken.Kind.values().length);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> Spoken.Part.CODEC.decode(buffer))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void an_ask_of_no_kind_is_refused() {
        var buffer = buffer();
        buffer.writeVarInt(42);
        buffer.writeVarInt(VillagerAsk.What.values().length);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> VillagerAsk.CODEC.decode(buffer))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
