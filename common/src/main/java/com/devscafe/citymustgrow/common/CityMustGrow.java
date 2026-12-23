package com.devscafe.citymustgrow.common;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.actor.PersonaReloadListener;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.command.ActorDebug;
import com.devscafe.citymustgrow.common.command.ContractDebug;
import com.devscafe.citymustgrow.common.command.DebugCommand;
import com.devscafe.citymustgrow.common.command.MarketDebug;
import com.devscafe.citymustgrow.common.command.RequestDebug;
import com.devscafe.citymustgrow.common.request.RequestReloadListener;
import com.devscafe.citymustgrow.common.request.RequestTable;
import com.devscafe.citymustgrow.common.request.Requests;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.server.SimulationSettings;
import com.devscafe.citymustgrow.common.trade.MarketPrices;
import com.devscafe.citymustgrow.common.trade.Markets;
import com.devscafe.citymustgrow.common.trade.PriceReloadListener;
import com.devscafe.citymustgrow.protocol.BuildZonesWatch;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import com.mojang.brigadier.CommandDispatcher;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composition root shared by both loaders. A loader creates one instance and forwards its
 * lifecycle events here; all wiring of ports to implementations happens in this module.
 */
public final class CityMustGrow {

    public static final Logger LOG = LoggerFactory.getLogger(CityMustGrowApi.MOD_ID);

    private final SimulationSettings settings = SimulationSettings.defaults();
    private final com.devscafe.citymustgrow.common.config.ConfigFile config = new com.devscafe.citymustgrow.common.config.ConfigFile();
    private final ContentHolder content = new ContentHolder(
            WorldContent.empty(settings.nutritionPerVillager()), settings.maxCatchUpDays(),
            new com.devscafe.citymustgrow.core.sim.Tuning(() -> config.config().decline(), () -> config.config().boom()));
    private final ContentReloadListener reloadListener =
            new ContentReloadListener(content, settings.nutritionPerVillager());
    private final MarketPrices prices = new MarketPrices();
    private final PriceReloadListener priceReloadListener = new PriceReloadListener(prices);
    private final Markets markets = new Markets(this::runtime, prices, content::content);
    private final RequestTable requestTable = new RequestTable();
    private final RequestReloadListener requestReloadListener = new RequestReloadListener(requestTable);
    private final Requests requests = new Requests(requestTable, prices);
    private final com.devscafe.citymustgrow.common.social.VillagerSocial social =
            new com.devscafe.citymustgrow.common.social.VillagerSocial(this::runtime);
    private final com.devscafe.citymustgrow.common.quest.Quests quests = new com.devscafe.citymustgrow.common.quest.Quests(
            (level, village) -> config.config().switches().enabled(com.devscafe.citymustgrow.core.app.Switches.System.QUESTS,
                    level.dimension().identifier().toString(), village.id()));
    private final com.devscafe.citymustgrow.common.quest.QuestDeeds questDeeds = new com.devscafe.citymustgrow.common.quest.QuestDeeds(quests);
    private final com.devscafe.citymustgrow.common.info.VillagerCards cards =
            new com.devscafe.citymustgrow.common.info.VillagerCards(requests, social, () -> config.config().vanillaTrading(), quests,
                    id -> this.personas.get(id));
    private final com.devscafe.citymustgrow.common.info.VillageBoards boards = new com.devscafe.citymustgrow.common.info.VillageBoards();
    private final Personas personas = new Personas();
    private final com.devscafe.citymustgrow.common.edit.EditSessions edits = new com.devscafe.citymustgrow.common.edit.EditSessions();
    private final com.devscafe.citymustgrow.common.edit.EditWand wand = new com.devscafe.citymustgrow.common.edit.EditWand(edits);
    private final PersonaReloadListener personaReloadListener = new PersonaReloadListener(personas);
    private final com.devscafe.citymustgrow.common.profession.OwnTradesReloadListener offersReloadListener =
            new com.devscafe.citymustgrow.common.profession.OwnTradesReloadListener();
    private final com.devscafe.citymustgrow.common.weapon.WeaponReloadListener weaponReloadListener =
            new com.devscafe.citymustgrow.common.weapon.WeaponReloadListener();
    /** Every vanilla villager entering the world becomes one of our people. */
    private final com.devscafe.citymustgrow.common.actor.VillagerSwap villagerSwap =
            new com.devscafe.citymustgrow.common.actor.VillagerSwap(com.devscafe.citymustgrow.common.actor.Townsfolk::persona);
    /** The players' sheets in their bodies: perks as attribute modifiers, riding taught (decision ficha-do-jogador). */
    private final com.devscafe.citymustgrow.common.sheet.SheetBody sheetBody = new com.devscafe.citymustgrow.common.sheet.SheetBody();
    /** The weapons in the players' hands: proficiencies, the off hand's strikes (decision armas-e-maos). */
    private final com.devscafe.citymustgrow.common.arms.ArmsBody armsBody = new com.devscafe.citymustgrow.common.arms.ArmsBody();
    /** Taverns, their mercenaries and companions, and the players' retinues (decision tavernas-e-mercenarios). */
    private final com.devscafe.citymustgrow.common.tavern.Companions companions = new com.devscafe.citymustgrow.common.tavern.Companions();
    /** The travellers who visit the taverns («taberna viva»). */
    private final com.devscafe.citymustgrow.common.tavern.Visitors visitors = new com.devscafe.citymustgrow.common.tavern.Visitors();
    private final com.devscafe.citymustgrow.common.tavern.Taverns taverns =
            new com.devscafe.citymustgrow.common.tavern.Taverns(personas, companions, visitors);
    /** Bandits on the road, their hideouts and raids (decision bandidos-e-desvantagem). */
    private final com.devscafe.citymustgrow.common.bandit.Bandits bandits =
            new com.devscafe.citymustgrow.common.bandit.Bandits(personas, player -> taverns.bodies().of(player.getUUID()));
    /** The Right to Rule and the royal villages (decision direito-de-reinar). */
    private final com.devscafe.citymustgrow.common.governance.Governance governance =
            new com.devscafe.citymustgrow.common.governance.Governance(this::runtime, content::content);
    /** The Cartographer's Hand: a governor's plan of their village (decision mao-do-cartografo). */
    private final com.devscafe.citymustgrow.common.cartography.Hands hands = new com.devscafe.citymustgrow.common.cartography.Hands(this::runtime);
    /** The caravan master: the player's party, its orders, companions' gear and growth, prisoners (decision mestre-da-caravana). */
    private final com.devscafe.citymustgrow.common.party.Caravan caravan = new com.devscafe.citymustgrow.common.party.Caravan(taverns,
            personas, companions, body -> bandits.bands().stream().anyMatch(band -> band.phase()
                    == com.devscafe.citymustgrow.common.bandit.Band.Phase.FLEEING && band.members().contains(body)), this::runtime);
    /** The troops under each player's command and their battle orders (decision formacoes). */
    private final com.devscafe.citymustgrow.common.formation.Warband warband =
            new com.devscafe.citymustgrow.common.formation.Warband(personas, player -> taverns.bodies().of(player));
    private ServerRuntime runtime;
    /** The mod as the loader built it: one per game instance. */
    private static volatile CityMustGrow running;

    public CityMustGrow(LoaderPlatform platform) {
        LOG.info("City Must Grow bootstrapping on {}", platform.loaderName());
        ClientPayloads.use(platform);
        content.buyingWith(prices::market);
        com.devscafe.citymustgrow.common.contract.ContractHub.install(markets);
        running = this;
        com.devscafe.citymustgrow.common.apprentice.Apprentices.enabledBy(() -> !config.config().switches().offSystems()
                .contains(com.devscafe.citymustgrow.core.app.Switches.System.APPRENTICESHIPS));
        com.devscafe.citymustgrow.common.apprentice.Apprentices.watchTheForge();
        com.devscafe.citymustgrow.common.sheet.Sheets.enabledBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.PROGRESSION, level.dimension().identifier().toString()));
        com.devscafe.citymustgrow.common.building.VillageAvenues.enabledBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.AVENUES, level.dimension().identifier().toString()));
        com.devscafe.citymustgrow.common.actor.Townsfolk.use(() -> personas.get(com.devscafe.citymustgrow.common.actor.Townsfolk.ID)
                .orElse(com.devscafe.citymustgrow.common.actor.Townsfolk.PERSONA));
        taverns.enabledBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.TAVERNS, level.dimension().identifier().toString()));
        taverns.visitorsBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.VISITORS, level.dimension().identifier().toString()));
        com.devscafe.citymustgrow.common.map.MapParties.register(taverns::parties);
        // Skill books (decision livros): their switch, and the perks they unlock counted beside the sheet's.
        com.devscafe.citymustgrow.common.reading.Readings.enabledBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.READING, level.dimension().identifier().toString()));
        com.devscafe.citymustgrow.common.sheet.Sheets.learnedFrom(com.devscafe.citymustgrow.common.reading.Readings::perks);
        com.devscafe.citymustgrow.common.tavern.Stall.alsoSells(com.devscafe.citymustgrow.common.reading.BookStall.WARES,
                com.devscafe.citymustgrow.common.reading.BookStall::offers);
        com.devscafe.citymustgrow.common.arms.Armouries.enabledBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.ARMS, level.dimension().identifier().toString()));
        bandits.configuredBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.BANDITS, level.dimension().identifier().toString()),
                () -> config.config().bandits());
        com.devscafe.citymustgrow.common.map.MapParties.register(bandits::parties);
        com.devscafe.citymustgrow.common.map.MapParties.register(com.devscafe.citymustgrow.common.map.VillagePlaces::parties);
        com.devscafe.citymustgrow.common.cartography.CartographersHandItem.usedWith(hands::open);
        taverns.bodies().steerWith(warband);
        // The trades (decision comercios): their switch, and the villages' goods made and used up each day.
        com.devscafe.citymustgrow.common.commerce.Commerce.enabledBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.COMMERCE, level.dimension().identifier().toString()));
        content.also(com.devscafe.citymustgrow.common.commerce.Commerce.daily(village ->
                !config.config().switches().offSystems().contains(com.devscafe.citymustgrow.core.app.Switches.System.COMMERCE)
                        && !config.config().switches().offVillages().contains(village.id())));
        governance.configuredBy(level -> config.config().switches().enabled(
                com.devscafe.citymustgrow.core.app.Switches.System.GOVERNANCE, level.dimension().identifier().toString()),
                () -> config.config().governance());
    }

    /** The Right to Rule and the royal villages; who governs a village ({@code Governance.governors}). */
    public com.devscafe.citymustgrow.common.governance.Governance governance() {
        return governance;
    }

    /** Loader hook: what a king does with his village (decision direito-de-reinar §7). */
    public void onGovernAct(ServerPlayer player, com.devscafe.citymustgrow.protocol.GovernAct act) {
        governance.onAct(player, act);
    }

    /** The Cartographer's Hand: who may use it, the plans it shows, the orders it gives. */
    public com.devscafe.citymustgrow.common.cartography.Hands hands() {
        return hands;
    }

    /** Loader hook: an order given with the Cartographer's Hand. */
    public void onHandAct(ServerPlayer player, com.devscafe.citymustgrow.protocol.HandAct act) {
        hands.act(player, act);
    }

    /** The caravan master's party management. */
    public com.devscafe.citymustgrow.common.party.Caravan caravan() {
        return caravan;
    }

    /** Loader hook: the player opened the caravan master or did something on it. */
    public void onPartyAct(ServerPlayer player, com.devscafe.citymustgrow.protocol.PartyAct act) {
        caravan.onAct(player, act);
    }

    /** The troops under each player's command and their battle orders. */
    public com.devscafe.citymustgrow.common.formation.Warband warband() {
        return warband;
    }

    /** Loader hook: an order from the player's formations menu. */
    public void onFormationCommand(ServerPlayer player, com.devscafe.citymustgrow.protocol.FormationCommand command) {
        warband.onCommand(player, command);
    }

    /** Bandits, their hideouts and raids. */
    public com.devscafe.citymustgrow.common.bandit.Bandits bandits() {
        return bandits;
    }

    /** The mod the loader built, for GameTests that drive what packets would (market orders). */
    public static Optional<CityMustGrow> running() {
        return Optional.ofNullable(running);
    }

    /** The content of the data packs loaded now. */
    public com.devscafe.citymustgrow.common.content.WorldContent content() {
        return content.content();
    }

    public Markets markets() {
        return markets;
    }

    /** The villages' daily simulator as loaded now (GameTests drive days with it). */
    public com.devscafe.citymustgrow.core.sim.VillageSimulator simulator() {
        return content.simulator();
    }

    public Requests requests() {
        return requests;
    }

    /** The player and a village's people: talk, gifts, favours, greetings. */
    public com.devscafe.citymustgrow.common.social.VillagerSocial social() {
        return social;
    }

    /** The cards a use on a village's people opens. */
    public com.devscafe.citymustgrow.common.info.VillagerCards cards() {
        return cards;
    }

    /** The server config file and the config in force (tests put another in force with {@code use}). */
    public com.devscafe.citymustgrow.common.config.ConfigFile configFile() {
        return config;
    }

    /** Villagers' requests listener; loaders register it under {@link RequestReloadListener#ID}. */
    public PreparableReloadListener requestReloadListener() {
        return requestReloadListener;
    }

    /** Data pack listener; loaders register it under {@link ContentReloadListener#ID}. */
    public PreparableReloadListener reloadListener() {
        return reloadListener;
    }

    /** Market prices listener; loaders register it under {@link PriceReloadListener#ID}. */
    public PreparableReloadListener priceReloadListener() {
        return priceReloadListener;
    }

    /** Actor personas listener; loaders register it under {@link PersonaReloadListener#ID}. */
    public PreparableReloadListener personaReloadListener() {
        return personaReloadListener;
    }

    /** The trades' offers listener; loaders register it under {@code OwnTradesReloadListener.ID}. */
    public PreparableReloadListener offersReloadListener() {
        return offersReloadListener;
    }

    /** What weapons are made of; loaders register it under {@code WeaponReloadListener.ID}. */
    public PreparableReloadListener weaponReloadListener() {
        return weaponReloadListener;
    }

    public Personas personas() {
        return personas;
    }

    /**
     * Loader hook for players using an entity: a use on one of a village's people opens their card
     * (villagers do not trade on their own unless the config says so), on its merchant its market;
     * sneak + use with a book on a villager opens its requests.
     */
    public InteractionResult onEntityUse(Player player, InteractionHand hand, Entity target) {
        var steed = com.devscafe.citymustgrow.common.cavalry.Steeds.onEntityUse(player, target);
        if (steed != InteractionResult.PASS) {
            return steed;
        }
        var traded = com.devscafe.citymustgrow.common.commerce.HorseDeeds.onEntityUse(player, hand, target);
        if (traded == InteractionResult.PASS) {
            traded = com.devscafe.citymustgrow.common.commerce.Stalls.onEntityUse(player, hand, target);
        }
        if (traded != InteractionResult.PASS) {
            return traded;
        }
        var asked = requests.onEntityUse(player, hand, target);
        if (asked != InteractionResult.PASS) {
            return asked;
        }
        var market = markets.onEntityUse(player, hand, target);
        if (market != InteractionResult.PASS) {
            return market;
        }
        var tavern = taverns.onEntityUse(player, hand, target);
        return tavern != InteractionResult.PASS ? tavern : cards.onEntityUse(player, hand, target);
    }

    /** Taverns, their keepers, the bands and companions for hire, and the players' retinues. */
    public com.devscafe.citymustgrow.common.tavern.Taverns taverns() {
        return taverns;
    }

    /** Companions listener; loaders register it under {@code Companions.ID}. */
    public PreparableReloadListener companionReloadListener() {
        return companions;
    }

    /** Tavern visitors listener; loaders register it under {@code Visitors.ID}. */
    public PreparableReloadListener visitorReloadListener() {
        return visitors;
    }

    /** Loader hook: the player hires a band or asks a companion to join at a tavern. */
    public void onTavernAct(ServerPlayer player, com.devscafe.citymustgrow.protocol.TavernAct act) {
        taverns.onAct(player, act);
    }

    /**
     * Loader hook for players using a block: the edit wand's. A lectern is vanilla's (and the
     * librarian's): a village is read at its board ({@link com.devscafe.citymustgrow.common.info.VillageBoardBlock}).
     */
    public InteractionResult onBlockUse(Player player, InteractionHand hand, BlockPos pos) {
        return wand.onUse(player, hand, pos);
    }

    /** Loader hook: a block was left-clicked. Anything but {@code PASS} stops the click (nothing is broken). */
    public InteractionResult onBlockAttack(Player player, InteractionHand hand, BlockPos pos) {
        return wand.onAttack(player, hand, pos);
    }

    /**
     * A village board was used: the book of the village whose land it is on, with its market to be
     * had from it if the village has no merchant of its own.
     */
    public void onBoardUse(ServerPlayer player, BlockPos pos) {
        var dimension = runtime().flatMap(server -> server.dimension(player.level().dimension()));
        var village = dimension.flatMap(found -> found.boardVillage(pos));
        if (dimension.isEmpty() || village.isEmpty()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("citymustgrow.board.no_village"), true);
            return;
        }
        boards.used(player, pos);
        dimension.get().sendBook(player, village.get(), !Markets.hasMerchant(village.get()));
    }

    /** A builder's table was used: the book of the village it stands in, where its works are read. */
    public void onBuildersTableUse(ServerPlayer player, BlockPos pos) {
        var dimension = runtime().flatMap(server -> server.dimension(player.level().dimension()));
        var village = dimension.flatMap(found -> found.boardVillage(pos));
        if (dimension.isEmpty() || village.isEmpty()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("citymustgrow.builders_table.no_village"), true);
            return;
        }
        dimension.get().sendBook(player, village.get(), false);
    }

    /**
     * A builder's table was used crouching (decision oficinas-vivas §3): the next of the village's
     * grown people who holds no office but the builder's is named the builder of its work; after the
     * last, nobody (the village chooses). Said to the player, with how many works the village does at once.
     */
    public void onBuildersTableChoose(ServerPlayer player, BlockPos pos) {
        var dimension = runtime().flatMap(server -> server.dimension(player.level().dimension()));
        var village = dimension.flatMap(found -> found.boardVillage(pos));
        if (dimension.isEmpty() || village.isEmpty()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("citymustgrow.builders_table.no_village"), true);
            return;
        }
        var home = village.get();
        var tables = dimension.get().level().getDataStorage()
                .computeIfAbsent(com.devscafe.citymustgrow.common.building.BuildersTablesSavedData.TYPE);
        var day = home.day();
        var candidates = home.census().livingPeople().stream()
                .filter(person -> person.adult(day))
                .filter(person -> !person.serving()
                        || person.office().filter(com.devscafe.citymustgrow.core.village.Inhabitant.BUILDER::equals).isPresent())
                .sorted(java.util.Comparator.comparing(com.devscafe.citymustgrow.core.village.Inhabitant::fullName)
                        .thenComparing(com.devscafe.citymustgrow.core.village.Inhabitant::id))
                .toList();
        var current = tables.at(pos);
        int at = current.map(id -> {
            for (int i = 0; i < candidates.size(); i++) {
                if (candidates.get(i).id().equals(id)) {
                    return i;
                }
            }
            return -1;
        }).orElse(-1);
        var next = at + 1 < candidates.size() ? java.util.Optional.of(candidates.get(at + 1)) : java.util.Optional.<com.devscafe.citymustgrow.core.village.Inhabitant>empty();
        tables.name(pos, home.id(), next.map(com.devscafe.citymustgrow.core.village.Inhabitant::id));
        int works = com.devscafe.citymustgrow.core.app.BuilderSlots.capacity(home);
        player.displayClientMessage(next.map(person -> net.minecraft.network.chat.Component.translatable(
                        "citymustgrow.builders_table.named", person.fullName(), works))
                .orElseGet(() -> net.minecraft.network.chat.Component.translatable("citymustgrow.builders_table.unnamed", works)), true);
    }

    /**
     * Loader hook: at the garrison panel the player chose the branch a soldier is upgraded into
     * (decision arvores-de-tropas §4). Taken or not, the panel is sent again as it is now.
     */
    public void onGarrisonBranch(ServerPlayer player, com.devscafe.citymustgrow.protocol.GarrisonBranch choice) {
        var defense = runtime().flatMap(server -> server.dimension(player.level().dimension())).map(dimension -> dimension.defense());
        if (defense.isEmpty()) {
            return;
        }
        if (defense.get().choose(player, choice.entity(), choice.branch())) {
            com.devscafe.citymustgrow.common.sheet.Sheets.practise(player,
                    com.devscafe.citymustgrow.core.progression.Practice.GARRISON_ORDER, 1);
        }
        defense.get().garrison(player.blockPosition())
                .ifPresent(panel -> com.devscafe.citymustgrow.common.connection.ClientPayloads.send(player, panel));
    }

    /**
     * Loader hook: at the garrison panel the player pays emeralds to hire a guard outright
     * (decision muralhas-e-guardas): any troop the village fields may be hired this way, at its own
     * price, when the village has room for it and the player can pay. The panel is sent again
     * either way, with a message if it failed.
     */
    public void onGarrisonHire(ServerPlayer player, com.devscafe.citymustgrow.protocol.GarrisonHire hire) {
        var defense = runtime().flatMap(server -> server.dimension(player.level().dimension())).map(dimension -> dimension.defense());
        if (defense.isEmpty()) {
            return;
        }
        var archetype = com.devscafe.citymustgrow.api.ResourceId.parse(hire.archetype());
        defense.get().hireForEmeralds(player, player.blockPosition(), archetype)
                .ifPresent(reason -> player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("citymustgrow.garrison.hire." + reason), true));
        defense.get().garrison(player.blockPosition())
                .ifPresent(panel -> com.devscafe.citymustgrow.common.connection.ClientPayloads.send(player, panel));
    }

    /** A strategist's table was used: the garrison panel of the village it stands in. */
    public void onStrategistTableUse(ServerPlayer player, BlockPos pos) {
        // Who uses the table commands the village: their leadership raises its guard cap (decision ficha-do-jogador).
        runtime().flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.defense().tableVillage(pos))
                .ifPresent(village -> com.devscafe.citymustgrow.common.sheet.Sheets.command(player, village.id()));
        var panel = runtime().flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.defense().garrison(pos));
        if (panel.isEmpty()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("citymustgrow.strategist_table.no_village"), true);
            return;
        }
        com.devscafe.citymustgrow.common.connection.ClientPayloads.send(player, panel.get());
    }

    /**
     * Loader hook: from the book opened at a board, the player asks for the census of its village.
     * The panel, or empty if the player no longer stands by a board of a village.
     */
    public java.util.Optional<com.devscafe.citymustgrow.protocol.CensusPanel> onCensusRequest(ServerPlayer player) {
        var at = boards.by(player);
        var dimension = runtime().flatMap(server -> server.dimension(player.level().dimension()));
        var panel = at.flatMap(pos -> dimension.flatMap(found -> found.boardVillage(pos)
                .map(village -> found.census(village, new com.devscafe.citymustgrow.protocol.MarketOffer.Anchor(
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, com.devscafe.citymustgrow.common.info.VillageBoards.REACH)))));
        panel.ifPresent(found -> com.devscafe.citymustgrow.common.connection.ClientPayloads.send(player, found));
        return panel;
    }

    /** A trading desk was used: the market of the village it serves. */
    public void onDeskUse(ServerPlayer player, BlockPos pos) {
        var village = runtime().flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.boardVillage(pos));
        if (village.isEmpty()) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("citymustgrow.board.no_village"), true);
            return;
        }
        markets.openAtDesk(player, village.get(), pos);
    }

    /** Loader hook: from the book opened at a board, the player asks for the market there. */
    public boolean onBoardMarket(ServerPlayer player) {
        var at = boards.by(player);
        var village = at.flatMap(pos -> runtime().flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.boardVillage(pos)));
        if (village.isEmpty()) {
            return false;
        }
        if (!markets.openAtBoard(player, village.get(), at.get())) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("citymustgrow.board.market_at_merchant",
                    village.get().name()), true);
            return false;
        }
        return true;
    }

    /**
     * Loader hook: what the player does with a mission (decision missoes): on a card, at the board
     * they used, or from the journal. Each answer is the screen sent again as it now is.
     */
    /** The journal of {@code player}: their apprenticeship first (decision aprendizes), then their missions. */
    public com.devscafe.citymustgrow.protocol.QuestList journal(ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        var missions = quests.journal(player, level);
        var views = new java.util.ArrayList<>(com.devscafe.citymustgrow.common.apprentice.ApprenticeCards.journal(player, level));
        views.addAll(missions.quests());
        return new com.devscafe.citymustgrow.protocol.QuestList(missions.kind(), missions.title(), views);
    }

    public void onQuestAct(ServerPlayer player, com.devscafe.citymustgrow.protocol.QuestAct act) {
        var level = player.level();
        boolean atBoard = act.entity() == com.devscafe.citymustgrow.protocol.QuestAct.BOARD_ENTITY;
        switch (act.action()) {
            case JOURNAL -> ClientPayloads.send(player, journal(player, level));
            case ABANDON -> {
                quests.abandon(player, level, act.quest());
                ClientPayloads.send(player, journal(player, level));
            }
            case BOARD -> boardVillage(player).ifPresent(village -> ClientPayloads.send(player, quests.boardList(level, village)));
            case ACCEPT -> {
                if (!atBoard) {
                    cards.onQuestAct(player, act);
                    return;
                }
                boardVillage(player).ifPresent(village -> {
                    quests.accept(player, level, village, act.key(), java.util.Optional.empty());
                    ClientPayloads.send(player, quests.boardList(level, village));
                });
            }
            case ASK, CHOOSE -> cards.onQuestAct(player, act);
        }
    }

    /** The village of the board the player used last, if it still stands within reach. */
    private java.util.Optional<com.devscafe.citymustgrow.core.village.Village> boardVillage(ServerPlayer player) {
        return boards.by(player).flatMap(pos -> runtime().flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.boardVillage(pos)));
    }

    /** The missions of the world (GameTests and commands). */
    public com.devscafe.citymustgrow.common.quest.Quests quests() {
        return quests;
    }

    /** The errands' deeds out in the world (decision missoes §11). */
    public com.devscafe.citymustgrow.common.quest.QuestDeeds questDeeds() {
        return questDeeds;
    }

    /** Loader hook: from a villager's card, the player asks them something. */
    public boolean onVillagerAsk(ServerPlayer player, com.devscafe.citymustgrow.protocol.VillagerAsk ask) {
        return cards.onAsk(player, ask);
    }

    /** Loader hook: a trade asked for on the market screen. */
    public void onMarketOrder(ServerPlayer player, MarketOrder order) {
        markets.onOrder(player, order);
    }

    /** Loader hook: an action asked for on the requests screen. */
    public void onRequestAction(ServerPlayer player, RequestAction action) {
        requests.onAction(player, action);
    }

    /** Loader hook: the player closed the requests screen. */
    public void onRequestClose(ServerPlayer player) {
        requests.onClose(player);
    }

    /** Loader hook: the player closed the market screen. */
    public void onMarketClose(ServerPlayer player) {
        markets.onClose(player);
    }

    /** Loader hook: the player shows or hides build zones (every dimension follows the switch). */
    public void onBuildZonesWatch(ServerPlayer player, BuildZonesWatch watch) {
        runtime().ifPresent(server -> server.dimensions()
                .forEach(dimension -> dimension.watchZones(player.getUUID(), watch.on())));
    }

    public void onServerStarted(MinecraftServer server) {
        var problems = new java.util.ArrayList<String>();
        config.reload(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT), problems::add);
        problems.forEach(problem -> LOG.error("{}", problem));
        runtime = ServerRuntime.start(server, settings, content, config::config, personas,
                level -> markets.grievances(level).heard(social::harmed), social::step);
        LOG.info("City Must Grow simulating {} villages in {} dimensions", runtime.villageCount(), runtime.dimensions().size());
    }

    /** Loader hook: an entity entered a server level (spawned, generated or loaded with its chunk). */
    public void onEntityLoad(Entity entity) {
        villagerSwap.entered(entity);
        com.devscafe.citymustgrow.common.cavalry.Steeds.entered(entity);
        com.devscafe.citymustgrow.common.sheet.SheetBody.loaded(entity);
        com.devscafe.citymustgrow.common.arms.ArmsBody.loaded(entity);
    }

    /** Loader hook: a living entity took {@code damage} (fighting teaches: decision ficha-do-jogador). */
    public void onLivingHurt(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource source,
                             float damage) {
        com.devscafe.citymustgrow.common.sheet.SheetPractice.hurt(victim, source, damage);
        armsBody.hurt(victim, source, damage);
        caravan.hurt(victim, source);
    }

    /**
     * Loader hook, before a living entity is hurt: whether the blow lands. One of the realm's arms
     * never hurts their own side, the player who leads them included ({@code FriendlyFire}).
     */
    public boolean allowDamage(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource source) {
        return !com.devscafe.citymustgrow.common.actor.FriendlyFire.spared(victim, source);
    }

    /** Loader hook: a living entity died. */
    public void onLivingDeath(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource source) {
        com.devscafe.citymustgrow.common.sheet.SheetPractice.died(victim, source);
        armsBody.died(victim, source);
        com.devscafe.citymustgrow.common.chronicle.DayWitness.died(victim, source);
        caravan.died(victim, source);
        questDeeds.died(victim, source);
    }

    /**
     * Loader hook: the player opened their character sheet (the identity tag) or asked for a perk
     * on it (decision ficha-do-jogador). Taken or not, the sheet is sent again as it is now.
     */
    public void onSheetAct(ServerPlayer player, com.devscafe.citymustgrow.protocol.SheetAct act) {
        if (act.action() == com.devscafe.citymustgrow.protocol.SheetAct.Action.TAKE) {
            com.devscafe.citymustgrow.common.sheet.Sheets.take(player, act.perk());
            sheetBody.follow(player);
        }
        // The reading tab's first, so the sheet opens with it (decision livros §7).
        ClientPayloads.send(player, com.devscafe.citymustgrow.common.reading.Readings.view(player));
        ClientPayloads.send(player, armsView(player));
        ClientPayloads.send(player, sheetView(player));
    }

    /** {@code player}'s weapon proficiencies and hands as the identity tag's «Armas» tab shows them (decision armas-e-maos). */
    public com.devscafe.citymustgrow.protocol.ArmsView armsView(ServerPlayer player) {
        var level = player.level();
        return com.devscafe.citymustgrow.common.arms.ArmsViews.of(com.devscafe.citymustgrow.common.arms.Armouries.on(level),
                com.devscafe.citymustgrow.common.arms.Armouries.of(level, player.getUUID()), player);
    }

    /** The weapons in the players' hands (GameTests). */
    public com.devscafe.citymustgrow.common.arms.ArmsBody armsBody() {
        return armsBody;
    }

    /** {@code player}'s character sheet as the identity tag shows it, with their journal of missions. */
    public com.devscafe.citymustgrow.protocol.PlayerSheetView sheetView(ServerPlayer player) {
        var level = player.level();
        return com.devscafe.citymustgrow.common.sheet.SheetViews.of(player.getName().getString(),
                com.devscafe.citymustgrow.common.sheet.Sheets.on(level),
                com.devscafe.citymustgrow.common.sheet.Sheets.of(level, player.getUUID()),
                com.devscafe.citymustgrow.core.progression.PerkTree.DEFAULT, quests.journal(player, level).quests(),
                com.devscafe.citymustgrow.common.apprentice.Apprentices.ranks(player));
    }

    /** The players' sheets in their bodies (GameTests). */
    public com.devscafe.citymustgrow.common.sheet.SheetBody sheetBody() {
        return sheetBody;
    }

    public void onServerTick(MinecraftServer server) {
        villagerSwap.tick();
        sheetBody.tick(server);
        armsBody.tick(server);
        taverns.tick(server);
        bandits.tick(server);
        governance.tick(server);
        hands.tick(server);
        caravan.tick(server);
        warband.tick(server);
        questDeeds.tick(server);
        com.devscafe.citymustgrow.common.apprentice.ApprenticeCards.tick(server);
        server.getAllLevels().forEach(com.devscafe.citymustgrow.common.actor.Prey::step);
        runtime().ifPresent(running -> running.tick(server.getAverageTickTimeNanos(),
                server.tickRateManager().nanosecondsPerTick()));
        if (server.getTickCount() % com.devscafe.citymustgrow.common.chronicle.DayWitness.LOOK_TICKS == 0) {
            runtime().ifPresent(running -> running.dimensions().forEach(com.devscafe.citymustgrow.common.chronicle.DayWitness::look));
        }
    }

    /** Loader hook: a player typed in the search box of the village chest they have open. */
    public void onVillageChestSearch(ServerPlayer player, com.devscafe.citymustgrow.protocol.VillageChestSearch search) {
        if (player.containerMenu instanceof com.devscafe.citymustgrow.protocol.VillageChestMenu menu) {
            menu.search(search.filtered() ? Optional.of(search.items()) : Optional.empty());
        }
    }

    /** Loader hook: a player asked for the book of the village they stand in. */
    /** Loader hook: the summary key. The village the player stands in, in a few words, and where its book is read. */
    public void onVillageSummaryRequest(ServerPlayer player) {
        var summary = runtime()
                .flatMap(server -> server.dimension(player.level().dimension()))
                .flatMap(dimension -> dimension.villageAt(player.blockPosition())
                        .map(village -> com.devscafe.citymustgrow.common.info.VillageInfo.summary(
                                com.devscafe.citymustgrow.common.info.VillageInfo.book(dimension, village, player.level().getGameTime()))));
        if (summary.isEmpty()) {
            player.displayClientMessage(Component.translatable("citymustgrow.book.no_village"), true);
            return;
        }
        player.displayClientMessage(summary.get(), false);
    }

    public void onServerStopped() {
        runtime = null;
        edits.clear();
    }

    /** The short name of {@code /citymustgrow}, for whoever types its commands all day. */
    public static final String ALIAS = "cmg";

    public void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                 net.minecraft.commands.CommandBuildContext build) {
        DebugCommand.register(dispatcher, this::runtime, content::content);
        dispatcher.register(net.minecraft.commands.Commands.literal(CityMustGrowApi.MOD_ID)
                .then(com.devscafe.citymustgrow.common.command.EditCommands.command(build, edits)
                        .requires(net.minecraft.commands.Commands.hasPermission(
                                net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))));
        // The node every registration above and below adds to: what the short name stands for.
        dispatcher.register(net.minecraft.commands.Commands.literal(ALIAS)
                .requires(net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS))
                .redirect(dispatcher.getRoot().getChild(CityMustGrowApi.MOD_ID)));
        com.devscafe.citymustgrow.common.command.ConfigCommands.register(dispatcher, config, this::runtime);
        com.devscafe.citymustgrow.common.command.WallCommands.register(dispatcher, this::runtime);
        MarketDebug.register(dispatcher, markets);
        RequestDebug.register(dispatcher, requests);
        ContractDebug.register(dispatcher);
        ActorDebug.register(dispatcher, personas);
        com.devscafe.citymustgrow.common.command.SocialDebug.register(dispatcher, social, this::runtime);
        com.devscafe.citymustgrow.common.reading.BookDebug.register(dispatcher);
        com.devscafe.citymustgrow.common.bandit.BanditDebug.register(dispatcher, bandits);
        com.devscafe.citymustgrow.common.governance.GovernanceDebug.register(dispatcher, governance);
        com.devscafe.citymustgrow.common.quest.QuestDebug.register(dispatcher, quests);
    }

    public Optional<ServerRuntime> runtime() {
        return Optional.ofNullable(runtime);
    }
}
