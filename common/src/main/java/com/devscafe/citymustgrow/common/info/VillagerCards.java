package com.devscafe.citymustgrow.common.info;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Gears;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.request.Requests;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

/**
 * What a use on one of a village's people opens: their card ({@link VillagerCard}), who they are,
 * and from it what the player may ask of them. Villagers no longer trade on their own (decision
 * villagers-oficios-e-governacao §5 and §6): a village trades at its merchant or its board. With
 * the server's {@code trading.vanilla} on, a plain use is the vanilla trade again and the card
 * opens sneaking.
 *
 * <p>A use with a name tag, a lead or a spawn egg is left to vanilla, as is any use on someone of
 * no village (a wandering trader is no villager here). Who has which card open is kept here, so an
 * ask is only answered for that person and while the player stays by them.
 */
public final class VillagerCards {

    /** The card closes, and asks are refused, when the player walks this far away. */
    public static final double REACH = 8;
    /** A villager belongs to the nearest village whose center is this close, when the census does not know it. */
    static final int VILLAGE_RANGE = 64;

    private final Map<ServerPlayer, Entity> open = new WeakHashMap<>();
    private final Requests requests;
    private final VillagerSocial social;
    private final BooleanSupplier vanillaTrading;
    private final Quests quests;
    private final java.util.function.Function<com.devscafe.citymustgrow.api.ResourceId,
            Optional<com.devscafe.citymustgrow.common.actor.Persona>> personas;

    public VillagerCards(Requests requests, VillagerSocial social, BooleanSupplier vanillaTrading, Quests quests) {
        this(requests, social, vanillaTrading, quests, id -> Optional.empty());
    }

    /** {@code personas}: the persona of an id, for what it rides, to show them whole on the card (decision ui-kit §figuras). */
    public VillagerCards(Requests requests, VillagerSocial social, BooleanSupplier vanillaTrading, Quests quests,
                         java.util.function.Function<com.devscafe.citymustgrow.api.ResourceId,
                                 Optional<com.devscafe.citymustgrow.common.actor.Persona>> personas) {
        this.requests = requests;
        this.social = social;
        this.vanillaTrading = vanillaTrading;
        this.quests = quests;
        this.personas = personas;
    }

    /** Loader hook: {@code PASS} unless this use opened a card (then vanilla, and its trade, must not act). */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        if (!(player instanceof ServerPlayer reader) || reader.isSpectator() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        var held = reader.getMainHandItem();
        if (held.is(Items.NAME_TAG) || held.is(Items.LEAD) || held.getItem() instanceof SpawnEggItem) {
            return InteractionResult.PASS;
        }
        boolean person = Townsfolk.is(target) || target instanceof Actor actor && actor.village().isPresent();
        if (!person) {
            return InteractionResult.PASS;
        }
        var card = card(reader, target);
        if (card.isEmpty()) {
            return InteractionResult.PASS;
        }
        open.put(reader, target);
        ClientPayloads.send(reader, card.get());
        greetAColleague(reader, target);
        return InteractionResult.SUCCESS;
    }

    /** A smith who opens a smith's card is greeted as one of the craft (decision aprendizes): the card's first words. */
    private void greetAColleague(ServerPlayer reader, Entity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return;
        }
        known(level, target).ifPresent(found -> com.devscafe.citymustgrow.common.apprentice.ApprenticeCards
                .greeting(reader, level, found.getValue(), target).ifPresent(line -> {
                    var relation = social.relation(level, new VillagerSocial.Person(found.getKey(), found.getValue()), reader.getUUID());
                    ClientPayloads.send(reader, new VillagerSays(target.getId(), VillagerSocial.spoken(line), relation.value(),
                            relation.band().key()));
                }));
    }

    /** Loader hook: the player asks something of the person on the card they have open. */
    public boolean onAsk(ServerPlayer player, VillagerAsk ask) {
        var target = open.get(player);
        if (target == null || target.getId() != ask.entity() || !reaches(player, target)) {
            open.remove(player);
            return false;
        }
        var answer = switch (ask.what()) {
            case GIFT -> social.give(player, target);
            case NEWS -> social.talk(player, target, Topic.NEWS);
            case RUMOURS -> social.talk(player, target, Topic.RUMOURS);
            case WORK -> social.talk(player, target, Topic.WORK);
            case FAMILY -> social.talk(player, target, Topic.FAMILY);
            case VILLAGE -> social.talk(player, target, Topic.VILLAGE);
            case FAVOUR -> social.talk(player, target, Topic.FAVOUR);
            case PEOPLE -> social.talk(player, target, Topic.PEOPLE);
            case COMPLIMENT -> social.gesture(player, target, com.devscafe.citymustgrow.core.social.Gesture.COMPLIMENT);
            case JOKE -> social.gesture(player, target, com.devscafe.citymustgrow.core.social.Gesture.JOKE);
            case TEASE -> social.gesture(player, target, com.devscafe.citymustgrow.core.social.Gesture.TEASE);
            case COMFORT -> social.gesture(player, target, com.devscafe.citymustgrow.core.social.Gesture.COMFORT);
            case COURT -> social.court(player, target);
            case PROPOSE -> social.propose(player, target);
            case ELOPE -> social.elope(player, target);
            case PERSUADE -> social.press(player, target, com.devscafe.citymustgrow.core.social.Speech.Approach.PERSUADE);
            case INTIMIDATE -> social.press(player, target, com.devscafe.citymustgrow.core.social.Speech.Approach.INTIMIDATE);
            case REQUESTS, TRADE -> Optional.<com.devscafe.citymustgrow.protocol.VillagerSays>empty();
        };
        if (ask.what() == VillagerAsk.What.REQUESTS) {
            return target instanceof Actor villager && villager.townsfolk() && requests.openFor(player, villager);
        }
        if (ask.what() == VillagerAsk.What.TRADE) {
            return trades(target) && ((Actor) target).openTrades(player);
        }
        answer.ifPresent(says -> ClientPayloads.send(player, says));
        return answer.isPresent();
    }

    /**
     * Loader hook: on the card they have open, the player takes what the person offers, asks them
     * about a mission, or settles one with them (decision missoes). What the person says to it shows
     * on the card, and the card is sent again as it now is.
     */
    public boolean onQuestAct(ServerPlayer player, QuestAct act) {
        var target = open.get(player);
        if (target == null || target.getId() != act.entity() || !reaches(player, target)
                || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        var known = known(level, target);
        if (known.isEmpty()) {
            return false;
        }
        var village = known.get().getKey();
        var person = known.get().getValue();
        Optional<Line> said = com.devscafe.citymustgrow.common.apprentice.ApprenticeCards.ours(act)
                ? com.devscafe.citymustgrow.common.apprentice.ApprenticeCards.act(player, level, village, person, target, act)
                : switch (act.action()) {
            case ACCEPT -> quests.accept(player, level, village, act.key(), Optional.of(person.id()))
                    ? Optional.of(Line.of("citymustgrow.quest.thanks")) : Optional.empty();
            case ASK -> quests.ask(player, level, village, person.id(), act.quest());
            case CHOOSE -> quests.choose(player, level, village, person.id(), act.quest(), act.key());
            case ABANDON, JOURNAL, BOARD -> Optional.empty();
        };
        said.ifPresent(line -> {
            var relation = social.relation(level, new VillagerSocial.Person(village, person), player.getUUID());
            ClientPayloads.send(player, new VillagerSays(target.getId(), VillagerSocial.spoken(line), relation.value(),
                    relation.band().key()));
        });
        card(player, target).ifPresent(card -> ClientPayloads.send(player, card));
        return said.isPresent();
    }

    /** The village and the census's entry of {@code target}, if the census knows them living. */
    private static Optional<Map.Entry<Village, Inhabitant>> known(ServerLevel level, Entity target) {
        VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        return villages.all().stream()
                .flatMap(village -> village.census().byBody(target.getUUID()).map(person -> Map.entry(village, person)).stream())
                .filter(found -> found.getValue().living())
                .findFirst();
    }

    /** The card the player has open now, if any and still within reach (tests and commands). */
    public Optional<VillagerCard> showing(ServerPlayer player) {
        return Optional.ofNullable(open.get(player)).filter(target -> reaches(player, target)).flatMap(target -> card(player, target));
    }

    /** Forgets the player's card (they closed it, or left). */
    public void onClose(ServerPlayer player) {
        open.remove(player);
    }

    /** The card of the person {@code target}, if they are of a village (or a villager near one). */
    Optional<VillagerCard> card(ServerPlayer player, Entity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        var known = villages.all().stream()
                .flatMap(village -> village.census().byBody(target.getUUID()).map(person -> Map.entry(village, person)).stream())
                .findFirst();
        Optional<Village> village = known.map(Map.Entry::getKey)
                .or(() -> target instanceof Actor actor ? actor.village().flatMap(villages::find) : Optional.empty())
                .or(() -> Townsfolk.is(target) ? nearest(villages, target) : Optional.empty());
        if (village.isEmpty() && target instanceof Actor actor && !actor.townsfolk()) {
            return Optional.empty();
        }
        var person = known.map(Map.Entry::getValue);
        var census = village.map(Village::census);
        String name = person.map(Inhabitant::fullName).orElseGet(() -> target.getName().getString());
        String spouse = person.flatMap(Inhabitant::spouse).flatMap(id -> census.flatMap(found -> found.find(id)))
                .map(Inhabitant::fullName).orElse("");
        var parents = person.map(Inhabitant::parents).orElse(java.util.List.of()).stream()
                .flatMap(id -> census.flatMap(found -> found.find(id)).stream()).map(Inhabitant::fullName).toList();
        int children = person.map(found -> (int) census.orElseThrow().livingPeople().stream()
                .filter(other -> other.parents().contains(found.id())).count()).orElse(0);
        var anchor = new MarketOffer.Anchor(target.getX(), target.getY(), target.getZ(), REACH);
        // Only someone the census knows can be talked with and given gifts (decision conversas-e-relacoes).
        var relation = known.filter(found -> found.getValue().living())
                .map(found -> social.relation(level, new VillagerSocial.Person(found.getKey(), found.getValue()), player.getUUID()));
        boolean talks = relation.isPresent();
        int value = relation.map(com.devscafe.citymustgrow.core.social.Relation::value).orElse(0);
        String band = relation.map(found -> found.band().key()).orElse("");
        String villageName = village.map(Village::name).orElse("");
        String temper = person.map(found -> com.devscafe.citymustgrow.core.social.Temper.of(found.id()).key()).orElse("");
        var missions = new java.util.ArrayList<com.devscafe.citymustgrow.protocol.QuestView>();
        known.filter(found -> found.getValue().living()).ifPresent(found -> {
            missions.addAll(com.devscafe.citymustgrow.common.apprentice.ApprenticeCards.forCard(player, level, found.getKey(),
                    found.getValue(), target));
            missions.addAll(quests.forCard(player, level, found.getKey(), found.getValue()));
        });
        if (target instanceof Actor villager && villager.townsfolk()) {
            String profession = villager.getVillagerData().profession().unwrapKey()
                    .filter(key -> !key.identifier().getPath().equals("none"))
                    .map(key -> key.identifier().toString()).orElse("");
            String activity = villager.activity();
            boolean home = villager.home().isPresent();
            return Optional.of(new VillagerCard(villager.getId(), name, villageName, profession,
                    villager.getVillagerData().level(), villager.child(), false, "", spouse, parents, children, activity,
                    home, requests.makes(villager), anchor, talks, value, band, trades(villager), temper,
                    missions, face(villager, person)).withGear(Gears.of(villager, Optional.empty())));
        }
        var actor = (Actor) target;
        String office = actor.persona().map(Object::toString).orElse("");
        String trade = person.flatMap(Inhabitant::trade).map(Object::toString).orElse("");
        return Optional.of(new VillagerCard(actor.getId(), name, villageName, office, 0, false, true, trade, spouse, parents,
                children, "serve", false, false, anchor, talks, value, band, false, temper, missions, face(actor, person))
                .withGear(Gears.of(actor, actor.persona().flatMap(personas))));
    }

    /** The face of {@code body}: of the sex the census's name for them says, if it knows them. */
    private static com.devscafe.citymustgrow.protocol.Face face(Actor body, Optional<Inhabitant> person) {
        return new com.devscafe.citymustgrow.protocol.Face(body.outfit(), body.getUUID(),
                person.map(com.devscafe.citymustgrow.common.census.LevelCensus::sexOf).orElse(body.sex()));
    }

    /** Whether {@code target} trades with a player now: one of the people with offers, and trading on. */
    private boolean trades(Entity target) {
        return vanillaTrading.getAsBoolean() && target instanceof Actor trader && trader.townsfolk() && trader.trades();
    }

    private static Optional<Village> nearest(VillagesSavedData villages, Entity target) {
        var at = new Position(target.getBlockX(), target.getBlockY(), target.getBlockZ());
        return villages.all().stream()
                .filter(village -> village.site().center().distanceSquared(at) <= (long) VILLAGE_RANGE * VILLAGE_RANGE)
                .min(java.util.Comparator.comparingLong((Village village) -> village.site().center().distanceSquared(at))
                        .thenComparing(Village::id));
    }

    private static boolean reaches(ServerPlayer player, Entity target) {
        return player.isAlive() && target.isAlive() && !target.isRemoved() && target.level() == player.level()
                && target.distanceToSqr(player) <= REACH * REACH;
    }
}
