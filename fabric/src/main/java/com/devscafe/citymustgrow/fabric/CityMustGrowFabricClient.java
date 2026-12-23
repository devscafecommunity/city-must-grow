package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.client.CityMustGrowClient;
import com.devscafe.citymustgrow.client.actor.ActorRenderer;
import com.devscafe.citymustgrow.client.contract.ContractScreen;
import com.devscafe.citymustgrow.client.village.VillageHud;
import com.devscafe.citymustgrow.client.village.VillageKeys;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.protocol.BuildZones;
import com.devscafe.citymustgrow.client.storehouse.VillageChestScreen;
import com.devscafe.citymustgrow.client.villager.TradeScreen;
import com.devscafe.citymustgrow.protocol.ContractMenu;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;
import com.devscafe.citymustgrow.protocol.Handshake;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.RequestState;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** Fabric client bootstrap: forwards Fabric client networking events to the shared client root. */
public final class CityMustGrowFabricClient implements ClientModInitializer {

    private static CityMustGrowClient client;

    /** The running client root, for client GameTests (null before the client initializes). */
    public static CityMustGrowClient client() {
        return client;
    }

    @Override
    public void onInitializeClient() {
        var client = new CityMustGrowClient();
        CityMustGrowFabricClient.client = client;
        // Registering the receiver is what advertises the versioned channel to the server.
        ClientConfigurationNetworking.registerGlobalReceiver(Handshake.TYPE,
                (payload, context) -> client.onHandshake(payload));
        ClientConfigurationConnectionEvents.DISCONNECT.register((handler, minecraft) -> client.onDisconnect());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> client.onDisconnect());
        // Public on Fabric through Fabric API's transitive access wideners.
        EntityRenderers.<Actor>register(ActorType.get(), ActorRenderer::new);
        EntityRenderers.<com.devscafe.citymustgrow.common.arms.ThrownJavelin>register(
                com.devscafe.citymustgrow.common.arms.ThrownJavelin.type(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        MenuScreens.register(ContractMenu.type(), ContractScreen::new);
        MenuScreens.register(VillageChestMenu.type(), VillageChestScreen::new);
        MenuScreens.register(TradeMenu.type(), TradeScreen::new);
        MenuScreens.register(com.devscafe.citymustgrow.protocol.CompanionGearMenu.type(),
                com.devscafe.citymustgrow.client.party.CompanionGearScreen::new);
        MenuScreens.register(com.devscafe.citymustgrow.protocol.ArmourersBenchMenu.type(),
                com.devscafe.citymustgrow.client.forge.ArmourersBenchScreen::new);
        ClientPlayNetworking.registerGlobalReceiver(VillageStatus.TYPE,
                (payload, context) -> client.onVillageStatus(payload));
        ClientPlayNetworking.registerGlobalReceiver(VillageBook.TYPE,
                (payload, context) -> client.onVillageBook(payload));
        ClientPlayNetworking.registerGlobalReceiver(MarketOffer.TYPE,
                (payload, context) -> client.onMarketOffer(payload));
        ClientPlayNetworking.registerGlobalReceiver(RequestState.TYPE,
                (payload, context) -> client.onRequestState(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.VillagerCard.TYPE,
                (payload, context) -> client.onVillagerCard(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.VillagerSays.TYPE,
                (payload, context) -> client.onVillagerSays(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.QuestList.TYPE,
                (payload, context) -> client.onQuestList(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.CensusPanel.TYPE,
                (payload, context) -> client.onCensusPanel(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.GarrisonPanel.TYPE,
                (payload, context) -> client.onGarrisonPanel(payload));
        ClientPlayNetworking.registerGlobalReceiver(BuildZones.TYPE,
                (payload, context) -> client.onBuildZones(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.KingdomMap.TYPE,
                (payload, context) -> client.onKingdomMap(payload));
        HudElementRegistry.addLast(VillageHud.ID, client.hud()::render);
        HudElementRegistry.addLast(com.devscafe.citymustgrow.client.map.MinimapHud.ID, client.maps().hud()::render);
        KeyBindingHelper.registerKeyBinding(com.devscafe.citymustgrow.client.map.KingdomMaps.OPEN);
        com.devscafe.citymustgrow.common.map.KingdomMapItem.opensWith(client.maps()::open);
        com.devscafe.citymustgrow.common.guide.GuideBookItem.opensWith(com.devscafe.citymustgrow.client.guide.GuideBooks::open);
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.PlayerSheetView.TYPE,
                (payload, context) -> client.onPlayerSheet(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.ArmsView.TYPE,
                (payload, context) -> client.onArmsView(payload));
        com.devscafe.citymustgrow.common.sheet.IdentityTagItem.opensWith(client::openSheet);
        com.devscafe.citymustgrow.common.sheet.IdentityTagItem.governsWith(client::openGovernance);
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.GovernPanel.TYPE,
                (payload, context) -> client.onGovernPanel(payload));
        com.devscafe.citymustgrow.common.party.CaravanMasterItem.opensWith(client::openParty);
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.PartyView.TYPE,
                (payload, context) -> client.onPartyView(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.TavernTalk.TYPE,
                (payload, context) -> client.onTavernTalk(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.ReadingView.TYPE,
                (payload, context) -> client.onReading(payload));
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.BookQuote.TYPE,
                (payload, context) -> client.onBookQuote(payload));
        KeyBindingHelper.registerKeyBinding(VillageKeys.SUMMARY);
        KeyBindingHelper.registerKeyBinding(VillageKeys.BUILD_ZONES);
        KeyBindingHelper.registerKeyBinding(VillageKeys.JOURNAL);
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.FormationState.TYPE,
                (payload, context) -> client.onFormationState(payload));
        HudElementRegistry.addLast(com.devscafe.citymustgrow.client.formation.FormationHud.ID, client.formations().hud()::render);
        KeyBindingHelper.registerKeyBinding(com.devscafe.citymustgrow.client.formation.FormationKeys.MENU);
        ClientTickEvents.START_CLIENT_TICK.register(client::onClientTickStart);
        ClientTickEvents.END_CLIENT_TICK.register(client::onClientTick);
        ClientPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.HandView.TYPE,
                (payload, context) -> client.onHandView(payload));
    }
}
