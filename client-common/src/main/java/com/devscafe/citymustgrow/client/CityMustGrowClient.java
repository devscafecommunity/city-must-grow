package com.devscafe.citymustgrow.client;

import com.devscafe.citymustgrow.client.market.MarketScreen;
import com.devscafe.citymustgrow.client.request.RequestScreen;
import com.devscafe.citymustgrow.client.village.BuildZoneOutline;
import com.devscafe.citymustgrow.client.village.VillageBookScreen;
import com.devscafe.citymustgrow.client.village.VillageHud;
import com.devscafe.citymustgrow.client.village.VillageKeys;
import com.devscafe.citymustgrow.protocol.BuildZones;
import com.devscafe.citymustgrow.protocol.BuildZonesWatch;
import com.devscafe.citymustgrow.protocol.Handshake;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.RequestState;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillageSummaryRequest;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client composition root shared by both loaders, the counterpart of {@code CityMustGrow} on the
 * server. A loader's client entrypoint creates one instance and forwards network events here.
 */
public final class CityMustGrowClient {

    private static final Logger LOG = LoggerFactory.getLogger("citymustgrow/client");

    private final ClientSession session = new ClientSession();
    private volatile VillageStatus status = VillageStatus.OUTSIDE;
    private final VillageHud hud = new VillageHud(() -> status);
    private final BuildZoneOutline zones = new BuildZoneOutline();
    private final com.devscafe.citymustgrow.client.map.KingdomMaps maps = new com.devscafe.citymustgrow.client.map.KingdomMaps();
    private final com.devscafe.citymustgrow.client.village.Highlight highlight = new com.devscafe.citymustgrow.client.village.Highlight();
    /** The plan of the village the player governs, on the ground while the Cartographer's Hand is held. */
    private final com.devscafe.citymustgrow.client.cartography.HandOutline hand = new com.devscafe.citymustgrow.client.cartography.HandOutline();
    /** The formations' menu and HUD (decision formacoes). */
    private final com.devscafe.citymustgrow.client.formation.ClientFormations formations =
            new com.devscafe.citymustgrow.client.formation.ClientFormations(command -> {
                if (session.connectedToCityMustGrow()) {
                    send(command);
                }
            });

    public void onHandshake(Handshake handshake) {
        session.onHandshake(handshake);
        LOG.info("Connected to a City Must Grow server (protocol v{})", handshake.protocolVersion());
    }

    public void onDisconnect() {
        session.onDisconnect();
        status = VillageStatus.OUTSIDE;
        zones.off();
        hand.update(com.devscafe.citymustgrow.protocol.HandView.NONE);
        maps.leave();
        formations.onDisconnect();
    }

    /** The formations' menu and HUD. */
    public com.devscafe.citymustgrow.client.formation.ClientFormations formations() {
        return formations;
    }

    /** The troops under the player's command and their standing orders, as the server last said. */
    public void onFormationState(com.devscafe.citymustgrow.protocol.FormationState state) {
        formations.onState(state);
    }

    /** Start of each client tick, before vanilla reads its keys: the formations' menu takes the number keys while open. */
    public void onClientTickStart(Minecraft minecraft) {
        formations.beforeTick(minecraft);
    }

    /** What the kingdom's map shows, as the server last said. */
    public void onKingdomMap(com.devscafe.citymustgrow.protocol.KingdomMap received) {
        maps.received(received);
    }

    /** The kingdom's map: the minimap, the map screen, the explored land. */
    public com.devscafe.citymustgrow.client.map.KingdomMaps maps() {
        return maps;
    }

    /** The village the player stands in, as the server last said (the HUD). */
    public void onVillageStatus(VillageStatus received) {
        status = received;
    }

    /** The land of the village the player stands in, while they show build zones. */
    public void onBuildZones(BuildZones received) {
        zones.update(received);
    }

    /**
     * The server sent the plan of the village the player governs (decision mao-do-cartografo): the
     * Hand was used (the screen opens), an order was ruled or the plan changed (shown in place if the
     * screen is open), and in any case the outlines on the ground follow it.
     */
    public void onHandView(com.devscafe.citymustgrow.protocol.HandView view) {
        hand.update(view);
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.devscafe.citymustgrow.client.cartography.HandScreen screen) {
            if (view.inside()) {
                screen.update(view);
            }
        } else if (view.open()) {
            minecraft.setScreen(new com.devscafe.citymustgrow.client.cartography.HandScreen(view, CityMustGrowClient::send,
                    java.util.Optional.of(maps.painter()), maps.dimension()));
        }
    }

    /** The plan the Cartographer's Hand shows on the ground. */
    public com.devscafe.citymustgrow.client.cartography.HandOutline hand() {
        return hand;
    }

    /** The server answered a book request: show it. */
    public void onVillageBook(VillageBook book) {
        Minecraft.getInstance().setScreen(new VillageBookScreen(book,
                () -> send(com.devscafe.citymustgrow.protocol.BoardMarketRequest.INSTANCE),
                () -> send(com.devscafe.citymustgrow.protocol.CensusRequest.INSTANCE),
                () -> send(com.devscafe.citymustgrow.protocol.QuestAct.board())));
    }

    /** The server sent a list of missions: the board's or the journal; refreshed in place if it is open. */
    public void onQuestList(com.devscafe.citymustgrow.protocol.QuestList list) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.devscafe.citymustgrow.client.quest.QuestScreen screen && screen.kind() == list.kind()) {
            screen.update(list);
        } else {
            minecraft.setScreen(new com.devscafe.citymustgrow.client.quest.QuestScreen(list, CityMustGrowClient::send,
                    key -> maps.openAt(java.util.Optional.of(key)),
                    () -> minecraft.player != null && com.devscafe.citymustgrow.client.map.KingdomMaps.carries(minecraft.player)));
        }
    }

    /** The identity tag was used: ask the server for the player's character sheet (decision ficha-do-jogador). */
    public void openSheet() {
        if (Minecraft.getInstance().getConnection() != null && session.connectedToCityMustGrow()) {
            send(com.devscafe.citymustgrow.protocol.SheetAct.open());
        }
    }

    /** The identity tag was used sneaking: a king asks to govern the village he stands in (decision direito-de-reinar). */
    public void openGovernance() {
        if (Minecraft.getInstance().getConnection() != null && session.connectedToCityMustGrow()) {
            send(com.devscafe.citymustgrow.protocol.GovernAct.open());
        }
    }

    /** The server sent a king's village as he governs it: refreshed in place if the screen is open. */
    public void onGovernPanel(com.devscafe.citymustgrow.protocol.GovernPanel panel) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.devscafe.citymustgrow.client.governance.GovernScreen screen) {
            screen.update(panel);
        } else {
            minecraft.setScreen(new com.devscafe.citymustgrow.client.governance.GovernScreen(panel, CityMustGrowClient::send));
        }
    }

    /** The caravan master was used: ask the server for the player's party (decision mestre-da-caravana). */
    public void openParty() {
        if (Minecraft.getInstance().getConnection() != null && session.connectedToCityMustGrow()) {
            send(com.devscafe.citymustgrow.protocol.PartyAct.open());
        }
    }

    /** The server sent the player's party: refreshed in place if it is open; a gear menu open stays open. */
    public void onPartyView(com.devscafe.citymustgrow.protocol.PartyView party) {
        com.devscafe.citymustgrow.client.party.PartyNotes.received(party, CityMustGrowClient::send);
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.devscafe.citymustgrow.client.party.PartyScreen screen) {
            screen.update(party);
        } else if (!(minecraft.screen instanceof com.devscafe.citymustgrow.client.party.CompanionGearScreen)) {
            minecraft.setScreen(new com.devscafe.citymustgrow.client.party.PartyScreen(party, CityMustGrowClient::send));
        }
    }

    /** The server sent the player's character sheet: refreshed in place if it is open. */
    public void onPlayerSheet(com.devscafe.citymustgrow.protocol.PlayerSheetView sheet) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.devscafe.citymustgrow.client.sheet.SheetScreen screen) {
            screen.update(sheet);
        } else {
            minecraft.setScreen(new com.devscafe.citymustgrow.client.sheet.SheetScreen(sheet, CityMustGrowClient::send));
        }
    }

    /** The server sent the player's reading (decision livros): kept for the sheet, which shows it again if open. */
    public void onReading(com.devscafe.citymustgrow.protocol.ReadingView reading) {
        com.devscafe.citymustgrow.client.reading.ReadingNotes.update(reading);
        if (Minecraft.getInstance().screen instanceof com.devscafe.citymustgrow.client.sheet.SheetScreen screen) {
            screen.readingChanged();
        }
    }

    /** A book was closed: its quote on a page of its own. */
    public void onBookQuote(com.devscafe.citymustgrow.protocol.BookQuote quote) {
        Minecraft.getInstance().setScreen(new com.devscafe.citymustgrow.client.reading.QuoteScreen(quote));
    }

    /** The server sent the player's weapon proficiencies (decision armas-e-maos), just before their sheet. */
    public void onArmsView(com.devscafe.citymustgrow.protocol.ArmsView view) {
        com.devscafe.citymustgrow.client.arms.ArmsTab.received(view);
        if (Minecraft.getInstance().screen instanceof com.devscafe.citymustgrow.client.sheet.SheetScreen screen) {
            screen.refreshArms();
        }
    }

    /** The server sent the census asked for from the book. */
    public void onCensusPanel(com.devscafe.citymustgrow.protocol.CensusPanel panel) {
        Minecraft.getInstance().setScreen(new com.devscafe.citymustgrow.client.census.CensusScreen(panel, highlight::show));
    }

    /** The player used a strategist's table: its village's garrison. */
    public void onGarrisonPanel(com.devscafe.citymustgrow.protocol.GarrisonPanel panel) {
        Minecraft.getInstance().setScreen(new com.devscafe.citymustgrow.client.defense.GarrisonScreen(panel, highlight::show,
                CityMustGrowClient::send, archetype -> send(new com.devscafe.citymustgrow.protocol.GarrisonHire(archetype))));
    }

    /** The server sent a talk in a tavern (someone there was used, or an act answered): refreshed in place if it is open. */
    public void onTavernTalk(com.devscafe.citymustgrow.protocol.TavernTalk talk) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof com.devscafe.citymustgrow.client.tavern.TavernTalkScreen screen && screen.with(talk)) {
            screen.update(talk);
        } else {
            minecraft.setScreen(new com.devscafe.citymustgrow.client.tavern.TavernTalkScreen(talk, CityMustGrowClient::send));
        }
    }

    /** Who the census or the garrison points out in the world now. */
    public com.devscafe.citymustgrow.client.village.Highlight highlight() {
        return highlight;
    }

    /** The server sent the card of a villager the player used. */
    public void onVillagerCard(com.devscafe.citymustgrow.protocol.VillagerCard card) {
        if (Minecraft.getInstance().screen instanceof com.devscafe.citymustgrow.client.villager.VillagerScreen screen
                && screen.refresh(card)) {
            return;
        }
        Minecraft.getInstance().setScreen(new com.devscafe.citymustgrow.client.villager.VillagerScreen(card, CityMustGrowClient::send));
    }

    /** The person on the card the player has open answered: the card shows it. */
    public void onVillagerSays(com.devscafe.citymustgrow.protocol.VillagerSays says) {
        if (Minecraft.getInstance().screen instanceof com.devscafe.citymustgrow.client.villager.VillagerScreen screen) {
            screen.said(says);
        }
    }

    /**
     * The server opened a market, answered an order, or closed the market: open, refresh or close
     * the market screen.
     */
    public void onMarketOffer(MarketOffer offer) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof MarketScreen screen) {
            if (offer.open()) {
                screen.update(offer);
            } else {
                screen.closeByServer();
            }
        } else if (offer.open()) {
            minecraft.setScreen(new MarketScreen(offer, CityMustGrowClient::send));
        }
    }

    /** The server opened a villager's requests, answered an action, or closed the screen. */
    public void onRequestState(RequestState state) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof RequestScreen screen) {
            if (state.open()) {
                screen.update(state);
            } else {
                screen.closeByServer();
            }
        } else if (state.open()) {
            minecraft.setScreen(new RequestScreen(state, CityMustGrowClient::send));
        }
    }

    private static void send(CustomPacketPayload payload) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            connection.send(new ServerboundCustomPayloadPacket(payload));
        }
    }

    /**
     * Client tick: the summary key asks the server for a summary of the village the player stands in;
     * the zones key switches the build zones outline, which the server then feeds.
     */
    public void onClientTick(Minecraft minecraft) {
        while (VillageKeys.SUMMARY.consumeClick()) {
            var connection = minecraft.getConnection();
            if (connection != null && minecraft.screen == null && session.connectedToCityMustGrow()) {
                connection.send(new ServerboundCustomPayloadPacket(VillageSummaryRequest.INSTANCE));
            }
        }
        while (VillageKeys.BUILD_ZONES.consumeClick()) {
            if (minecraft.getConnection() != null && minecraft.player != null && session.connectedToCityMustGrow()) {
                boolean on = zones.toggle();
                send(new BuildZonesWatch(on));
                minecraft.player.displayClientMessage(
                        Component.translatable(on ? "citymustgrow.zones.on" : "citymustgrow.zones.off"), true);
            }
        }
        while (VillageKeys.JOURNAL.consumeClick()) {
            if (minecraft.getConnection() != null && minecraft.screen == null && session.connectedToCityMustGrow()) {
                send(com.devscafe.citymustgrow.protocol.QuestAct.journal());
            }
        }
        zones.tick(minecraft);
        hand.tick(minecraft);
        highlight.tick(minecraft);
        maps.tick(minecraft);
    }

    public BuildZoneOutline zones() {
        return zones;
    }

    public VillageHud hud() {
        return hud;
    }

    public VillageStatus status() {
        return status;
    }

    public ClientSession session() {
        return session;
    }
}
