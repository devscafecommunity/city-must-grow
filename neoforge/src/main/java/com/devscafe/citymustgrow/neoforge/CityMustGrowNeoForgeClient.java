package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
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
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge client bootstrap, loaded only on the physical client: forwards to the shared client root. */
@Mod(value = CityMustGrowApi.MOD_ID, dist = Dist.CLIENT)
public final class CityMustGrowNeoForgeClient {

    public CityMustGrowNeoForgeClient(IEventBus modBus) {
        var client = new CityMustGrowClient();
        modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> {
            event.register(Handshake.TYPE, (payload, context) -> client.onHandshake(payload));
            event.register(VillageStatus.TYPE, (payload, context) -> client.onVillageStatus(payload));
            event.register(VillageBook.TYPE, (payload, context) -> client.onVillageBook(payload));
            event.register(MarketOffer.TYPE, (payload, context) -> client.onMarketOffer(payload));
            event.register(RequestState.TYPE, (payload, context) -> client.onRequestState(payload));
            event.register(com.devscafe.citymustgrow.protocol.VillagerCard.TYPE, (payload, context) -> client.onVillagerCard(payload));
            event.register(com.devscafe.citymustgrow.protocol.VillagerSays.TYPE, (payload, context) -> client.onVillagerSays(payload));
            event.register(com.devscafe.citymustgrow.protocol.QuestList.TYPE, (payload, context) -> client.onQuestList(payload));
            event.register(com.devscafe.citymustgrow.protocol.PlayerSheetView.TYPE, (payload, context) -> client.onPlayerSheet(payload));
            event.register(com.devscafe.citymustgrow.protocol.ArmsView.TYPE, (payload, context) -> client.onArmsView(payload));
            event.register(com.devscafe.citymustgrow.protocol.CensusPanel.TYPE, (payload, context) -> client.onCensusPanel(payload));
            event.register(com.devscafe.citymustgrow.protocol.GarrisonPanel.TYPE, (payload, context) -> client.onGarrisonPanel(payload));
            event.register(BuildZones.TYPE, (payload, context) -> client.onBuildZones(payload));
            event.register(com.devscafe.citymustgrow.protocol.KingdomMap.TYPE, (payload, context) -> client.onKingdomMap(payload));
            event.register(com.devscafe.citymustgrow.protocol.TavernTalk.TYPE, (payload, context) -> client.onTavernTalk(payload));
            event.register(com.devscafe.citymustgrow.protocol.ReadingView.TYPE, (payload, context) -> client.onReading(payload));
            event.register(com.devscafe.citymustgrow.protocol.BookQuote.TYPE, (payload, context) -> client.onBookQuote(payload));
            event.register(com.devscafe.citymustgrow.protocol.GovernPanel.TYPE, (payload, context) -> client.onGovernPanel(payload));
            event.register(com.devscafe.citymustgrow.protocol.HandView.TYPE, (payload, context) -> client.onHandView(payload));
            event.register(com.devscafe.citymustgrow.protocol.PartyView.TYPE, (payload, context) -> client.onPartyView(payload));
            event.register(com.devscafe.citymustgrow.protocol.FormationState.TYPE, (payload, context) -> client.onFormationState(payload));
        });
        modBus.addListener(RegisterGuiLayersEvent.class, event -> {
            event.registerAboveAll(VillageHud.ID, client.hud()::render);
            event.registerAboveAll(com.devscafe.citymustgrow.client.map.MinimapHud.ID, client.maps().hud()::render);
            event.registerAboveAll(com.devscafe.citymustgrow.client.formation.FormationHud.ID, client.formations().hud()::render);
        });
        com.devscafe.citymustgrow.common.map.KingdomMapItem.opensWith(client.maps()::open);
        com.devscafe.citymustgrow.common.guide.GuideBookItem.opensWith(com.devscafe.citymustgrow.client.guide.GuideBooks::open);
        com.devscafe.citymustgrow.common.sheet.IdentityTagItem.opensWith(client::openSheet);
        com.devscafe.citymustgrow.common.sheet.IdentityTagItem.governsWith(client::openGovernance);
        com.devscafe.citymustgrow.common.party.CaravanMasterItem.opensWith(client::openParty);
        modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
            event.register(com.devscafe.citymustgrow.client.map.KingdomMaps.OPEN);
            event.register(VillageKeys.SUMMARY);
            event.register(VillageKeys.BUILD_ZONES);
            event.register(VillageKeys.JOURNAL);
            event.register(com.devscafe.citymustgrow.client.formation.FormationKeys.MENU);
        });
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> client.onClientTickStart(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> client.onClientTick(Minecraft.getInstance()));
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> client.onDisconnect());
        modBus.addListener(RegisterMenuScreensEvent.class, event -> {
            event.register(ContractMenu.type(), ContractScreen::new);
            event.register(VillageChestMenu.type(), VillageChestScreen::new);
            event.register(TradeMenu.type(), TradeScreen::new);
            event.register(com.devscafe.citymustgrow.protocol.CompanionGearMenu.type(),
                    com.devscafe.citymustgrow.client.party.CompanionGearScreen::new);
            event.register(com.devscafe.citymustgrow.protocol.ArmourersBenchMenu.type(),
                    com.devscafe.citymustgrow.client.forge.ArmourersBenchScreen::new);
        });
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> {
                    event.<Actor>registerEntityRenderer(ActorType.get(), ActorRenderer::new);
                    event.<com.devscafe.citymustgrow.common.arms.ThrownJavelin>registerEntityRenderer(
                            com.devscafe.citymustgrow.common.arms.ThrownJavelin.type(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
                });
    }
}
