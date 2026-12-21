package com.devscafe.citymustgrow.fabric;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.contract.ContractBlocks;
import com.devscafe.citymustgrow.common.defense.StrategistTableBlocks;
import com.devscafe.citymustgrow.common.contract.ContractEntity;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.common.worldgen.GeneratedVillages;
import com.devscafe.citymustgrow.protocol.ContractMenu;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import com.devscafe.citymustgrow.common.actor.PersonaReloadListener;
import com.devscafe.citymustgrow.common.connection.ClientRequirement;
import com.devscafe.citymustgrow.common.connection.HandshakeTask;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import com.devscafe.citymustgrow.common.request.RequestReloadListener;
import com.devscafe.citymustgrow.common.trade.PriceReloadListener;
import com.devscafe.citymustgrow.protocol.BuildZones;
import com.devscafe.citymustgrow.protocol.BuildZonesWatch;
import com.devscafe.citymustgrow.protocol.Handshake;
import com.devscafe.citymustgrow.protocol.MarketClose;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.protocol.RequestClose;
import com.devscafe.citymustgrow.protocol.RequestState;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillageSummaryRequest;
import com.devscafe.citymustgrow.protocol.BoardMarketRequest;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;
import com.devscafe.citymustgrow.protocol.VillageChestSearch;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.InteractionResult;

/** Fabric bootstrap: forwards Fabric API events to the shared composition root. */
public final class CityMustGrowFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        var mod = new CityMustGrow(new FabricPlatform());
        ActorType.bind(Registry.register(BuiltInRegistries.ENTITY_TYPE, ActorType.KEY, ActorType.create()));
        var kingdomMap = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.map.KingdomMapItem.KEY,
                com.devscafe.citymustgrow.common.map.KingdomMapItem.create());
        com.devscafe.citymustgrow.common.map.KingdomMapItem.bind(kingdomMap);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(kingdomMap));
        var identityTag = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.sheet.IdentityTagItem.KEY,
                com.devscafe.citymustgrow.common.sheet.IdentityTagItem.create());
        com.devscafe.citymustgrow.common.sheet.IdentityTagItem.bind(identityTag);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(identityTag));
        var cartographersHand = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.cartography.CartographersHandItem.KEY,
                com.devscafe.citymustgrow.common.cartography.CartographersHandItem.create());
        com.devscafe.citymustgrow.common.cartography.CartographersHandItem.bind(cartographersHand);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(cartographersHand));
        registerBooks();
        // The Right to Rule (decision direito-de-reinar): the charter, in the tools tab.
        var charter = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.governance.RightToRuleItem.KEY,
                com.devscafe.citymustgrow.common.governance.RightToRuleItem.create());
        com.devscafe.citymustgrow.common.governance.RightToRuleItem.bind(charter);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(charter));
        registerCaravanMaster(mod);
        // The weapons (decision armas-e-maos): the items of the table, the thrown javelin, the combat tab.
        com.devscafe.citymustgrow.common.arms.WeaponItems.all().forEach(weapon -> com.devscafe.citymustgrow.common.arms.WeaponItems
                .bind(weapon, Registry.register(BuiltInRegistries.ITEM, weapon.key(), weapon.create())));
        com.devscafe.citymustgrow.common.arms.ThrownJavelin.bind(Registry.register(BuiltInRegistries.ENTITY_TYPE,
                com.devscafe.citymustgrow.common.arms.ThrownJavelin.KEY, com.devscafe.citymustgrow.common.arms.ThrownJavelin.create()));
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.COMBAT)
                .register(entries -> com.devscafe.citymustgrow.common.arms.WeaponItems.items().forEach(entries::accept));
        registerCommerce();
        registerPilgrimsGarb();
        registerWeapons();
        registerForge();
        registerCreativeTabs();
        FabricDefaultAttributeRegistry.register(ActorType.get(), Actor.createAttributes());
        var contract = Registry.register(BuiltInRegistries.BLOCK, ContractBlocks.BLOCK_KEY, ContractBlocks.createBlock());
        Registry.register(BuiltInRegistries.ITEM, ContractBlocks.ITEM_KEY, ContractBlocks.createItem(contract));
        ContractBlocks.bind(contract, Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ContractBlocks.ENTITY_KEY,
                FabricBlockEntityTypeBuilder.create(ContractEntity::new, contract).build()));
        // Public on Fabric through Fabric API's transitive access wideners.
        ContractMenu.bind(Registry.register(BuiltInRegistries.MENU, ContractMenu.KEY,
                new MenuType<>(ContractMenu::new, FeatureFlags.VANILLA_SET)));
        VillageChestBlocks.bind(Registry.register(BuiltInRegistries.BLOCK, VillageChestBlocks.BLOCK_KEY,
                VillageChestBlocks.createBlock()));
        Registry.register(BuiltInRegistries.ITEM, VillageChestBlocks.ITEM_KEY, VillageChestBlocks.createItem(VillageChestBlocks.block()));
        StrategistTableBlocks.bind(Registry.register(BuiltInRegistries.BLOCK, StrategistTableBlocks.BLOCK_KEY,
                StrategistTableBlocks.createBlock()));
        Registry.register(BuiltInRegistries.ITEM, StrategistTableBlocks.ITEM_KEY,
                StrategistTableBlocks.createItem(StrategistTableBlocks.block()));
        com.devscafe.citymustgrow.common.building.BuildersTableBlocks.bind(Registry.register(BuiltInRegistries.BLOCK,
                com.devscafe.citymustgrow.common.building.BuildersTableBlocks.BLOCK_KEY,
                com.devscafe.citymustgrow.common.building.BuildersTableBlocks.createBlock()));
        Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.building.BuildersTableBlocks.ITEM_KEY,
                com.devscafe.citymustgrow.common.building.BuildersTableBlocks.createItem(
                        com.devscafe.citymustgrow.common.building.BuildersTableBlocks.block()));
        com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.bind(Registry.register(BuiltInRegistries.BLOCK, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.BLOCK_KEY, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createBlock()));
        Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.ITEM_KEY, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createItem(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.block()));
        net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper.register(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.ID, 1, 1, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.block());
        Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.PROFESSION_KEY, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createProfession());
        registerOwnProfessions();
        com.devscafe.citymustgrow.common.info.VillageBoardBlocks.bind(Registry.register(BuiltInRegistries.BLOCK,
                com.devscafe.citymustgrow.common.info.VillageBoardBlocks.BLOCK_KEY,
                com.devscafe.citymustgrow.common.info.VillageBoardBlocks.createBlock()));
        Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.info.VillageBoardBlocks.ITEM_KEY,
                com.devscafe.citymustgrow.common.info.VillageBoardBlocks.createItem(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block()));
        VillageChestMenu.bind(Registry.register(BuiltInRegistries.MENU, VillageChestMenu.KEY,
                new MenuType<>(VillageChestMenu::new, FeatureFlags.VANILLA_SET)));
        TradeMenu.bind(Registry.register(BuiltInRegistries.MENU, TradeMenu.KEY,
                new MenuType<>(TradeMenu::new, FeatureFlags.VANILLA_SET)));
        // The villages the world generates: ours, under vanilla's names (decision geracao-de-vilas).
        GeneratedVillages.bind(Registry.register(BuiltInRegistries.STRUCTURE_TYPE, GeneratedVillages.TYPE_KEY,
                GeneratedVillages.createType()));
        GeneratedVillages.bind(Registry.register(BuiltInRegistries.STRUCTURE_PIECE, GeneratedVillages.HALL_KEY,
                GeneratedVillages.createHallPiece()));
        GeneratedVillages.bindBuilding(Registry.register(BuiltInRegistries.STRUCTURE_PIECE, GeneratedVillages.BUILDING_KEY,
                GeneratedVillages.createBuildingPiece()));
        GeneratedVillages.bindWay(Registry.register(BuiltInRegistries.STRUCTURE_PIECE, GeneratedVillages.WAY_KEY,
                GeneratedVillages.createWayPiece()));
        ServerLifecycleEvents.SERVER_STARTED.register(mod::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> mod.onServerStopped());
        ServerTickEvents.END_SERVER_TICK.register(mod::onServerTick);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> mod.onEntityLoad(entity));
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register(
                (entity, source, baseDamageTaken, damageTaken, blocked) -> mod.onLivingHurt(entity, source, damageTaken));
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register(mod::onLivingDeath);
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register(
                (entity, source, amount) -> mod.allowDamage(entity, source));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                mod.registerCommands(dispatcher, registries));
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(ContentReloadListener.ID, mod.reloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(PriceReloadListener.ID, mod.priceReloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(RequestReloadListener.ID, mod.requestReloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(PersonaReloadListener.ID, mod.personaReloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(com.devscafe.citymustgrow.common.tavern.Companions.ID,
                mod.companionReloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(com.devscafe.citymustgrow.common.tavern.Visitors.ID,
                mod.visitorReloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(
                com.devscafe.citymustgrow.common.profession.OwnTradesReloadListener.ID, mod.offersReloadListener());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(com.devscafe.citymustgrow.common.reading.Books.ID,
                new com.devscafe.citymustgrow.common.reading.Books());
        ResourceLoader.get(PackType.SERVER_DATA).registerReloader(
                com.devscafe.citymustgrow.common.weapon.WeaponReloadListener.ID, mod.weaponReloadListener());
        // Fabric fires for both interact packets; the positioned one (hit != null) always precedes the plain one.
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                hit == null ? mod.onEntityUse(player, hand, entity) : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> mod.onBlockUse(player, hand, hit.getBlockPos()));
        AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> mod.onBlockAttack(player, hand, pos));
        registerConnection();
        registerVillageInfo(mod);
        registerMarket(mod);
        registerRequests(mod);
        PayloadTypeRegistry.playC2S().register(VillageChestSearch.TYPE, VillageChestSearch.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(VillageChestSearch.TYPE,
                (payload, context) -> mod.onVillageChestSearch(context.player(), payload));
    }

    /**
     * The mod's own trades (decision oficios-proprios): each one's workstation block and item, its job
     * site and its profession; the workstations in the mod's own tabs.
     */
    private static void registerOwnProfessions() {
        var items = new java.util.ArrayList<net.minecraft.world.item.Item>();
        for (var own : com.devscafe.citymustgrow.common.profession.OwnProfession.values()) {
            var block = Registry.register(BuiltInRegistries.BLOCK, own.blockKey(), own.createBlock());
            own.bind(block);
            items.add(Registry.register(BuiltInRegistries.ITEM, own.itemKey(), own.createItem(block)));
            net.fabricmc.fabric.api.object.builder.v1.world.poi.PointOfInterestHelper.register(own.stationId(), 1, 1, block);
            Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, own.professionKey(), own.createProfession());
        }
    }

    /** The caravan master (decision mestre-da-caravana): the item, the companion gear menu and the party's payloads. */
    private static void registerCaravanMaster(CityMustGrow mod) {
        var caravanMaster = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.party.CaravanMasterItem.KEY,
                com.devscafe.citymustgrow.common.party.CaravanMasterItem.create());
        com.devscafe.citymustgrow.common.party.CaravanMasterItem.bind(caravanMaster);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(caravanMaster));
        com.devscafe.citymustgrow.protocol.CompanionGearMenu.bind(Registry.register(BuiltInRegistries.MENU,
                com.devscafe.citymustgrow.protocol.CompanionGearMenu.KEY,
                new MenuType<>(com.devscafe.citymustgrow.protocol.CompanionGearMenu::new, FeatureFlags.VANILLA_SET)));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.PartyView.TYPE,
                com.devscafe.citymustgrow.protocol.PartyView.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.PartyAct.TYPE,
                com.devscafe.citymustgrow.protocol.PartyAct.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.PartyAct.TYPE,
                (payload, context) -> mod.onPartyAct(context.player(), payload));
    }

    /** The trades (decision comercios): the goods of no use but their worth, the horse deed, their creative tab. */
    private static void registerCommerce() {
        com.devscafe.citymustgrow.common.commerce.LuxuryItems.all().forEach(good -> com.devscafe.citymustgrow.common.commerce.LuxuryItems
                .bind(good, Registry.register(BuiltInRegistries.ITEM, good.key(), good.create())));
        var deed = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.commerce.HorseDeedItem.KEY,
                com.devscafe.citymustgrow.common.commerce.HorseDeedItem.create());
        com.devscafe.citymustgrow.common.commerce.HorseDeedItem.bind(deed);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.INGREDIENTS)
                .register(entries -> com.devscafe.citymustgrow.common.commerce.LuxuryItems.items().forEach(entries::accept));
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(deed));
    }

    /** Skill books (decision livros): what a book carries, the book item and its place in the creative tabs. */
    private static void registerBooks() {
        com.devscafe.citymustgrow.common.reading.BookComponents.bind(
                Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, com.devscafe.citymustgrow.common.reading.BookComponents.BOOK_ID,
                        com.devscafe.citymustgrow.common.reading.BookComponents.createBook()),
                Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
                        com.devscafe.citymustgrow.common.reading.BookComponents.BOOKMARK_ID,
                        com.devscafe.citymustgrow.common.reading.BookComponents.createBookmark()));
        var book = Registry.register(BuiltInRegistries.ITEM, com.devscafe.citymustgrow.common.reading.SkillBookItem.KEY,
                com.devscafe.citymustgrow.common.reading.SkillBookItem.create());
        com.devscafe.citymustgrow.common.reading.SkillBookItem.bind(book);
        net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.modifyEntriesEvent(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)
                .register(entries -> entries.accept(book));
    }

    /** The Veste de Peregrino (decision itens-do-mod): one armour material, four items. */
    private static void registerPilgrimsGarb() {
        var hood = Registry.register(BuiltInRegistries.ITEM,
                com.devscafe.citymustgrow.common.item.Wearables.HOOD_KEY, com.devscafe.citymustgrow.common.item.Wearables.createHood());
        var cloak = Registry.register(BuiltInRegistries.ITEM,
                com.devscafe.citymustgrow.common.item.Wearables.CLOAK_KEY, com.devscafe.citymustgrow.common.item.Wearables.createCloak());
        var leggings = Registry.register(BuiltInRegistries.ITEM,
                com.devscafe.citymustgrow.common.item.Wearables.LEGGINGS_KEY, com.devscafe.citymustgrow.common.item.Wearables.createLeggings());
        var boots = Registry.register(BuiltInRegistries.ITEM,
                com.devscafe.citymustgrow.common.item.Wearables.BOOTS_KEY, com.devscafe.citymustgrow.common.item.Wearables.createBoots());
        com.devscafe.citymustgrow.common.item.Wearables.bind(hood, cloak, leggings, boots);
    }

    /** Weapons by parts (decision forja-e-armas): the stack's component and the one item that carries it. */
    private static void registerWeapons() {
        com.devscafe.citymustgrow.common.weapon.WeaponComponent.bind(Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
                com.devscafe.citymustgrow.common.weapon.WeaponComponent.ID,
                com.devscafe.citymustgrow.common.weapon.WeaponComponent.create()));
        com.devscafe.citymustgrow.common.weapon.WeaponItem.bind(Registry.register(BuiltInRegistries.ITEM,
                com.devscafe.citymustgrow.common.weapon.WeaponItem.KEY, com.devscafe.citymustgrow.common.weapon.WeaponItem.create()));
    }

    /** The forge (decision forja-e-armas, phase 2): its stations, the metal on its way, the tools and the bench's menu. */
    private static void registerForge() {
        com.devscafe.citymustgrow.common.forge.ForgeContent.components((id, type) ->
                Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, type));
        com.devscafe.citymustgrow.common.forge.ForgeContent.blocks((key, block) -> Registry.register(BuiltInRegistries.BLOCK, key, block));
        com.devscafe.citymustgrow.common.forge.ForgeContent.items((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
        com.devscafe.citymustgrow.common.forge.ForgeContent.bind(Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
                com.devscafe.citymustgrow.common.forge.ForgeContent.ENTITY_KEY,
                FabricBlockEntityTypeBuilder.create(com.devscafe.citymustgrow.common.forge.StationBlockEntity::new,
                        com.devscafe.citymustgrow.common.forge.ForgeContent.holdingBlocks().toArray(net.minecraft.world.level.block.Block[]::new)).build()));
        com.devscafe.citymustgrow.protocol.ArmourersBenchMenu.bind(Registry.register(BuiltInRegistries.MENU,
                com.devscafe.citymustgrow.protocol.ArmourersBenchMenu.KEY,
                new MenuType<>(com.devscafe.citymustgrow.protocol.ArmourersBenchMenu::new, FeatureFlags.VANILLA_SET)));
    }

    /** The mod's own creative tabs; what goes in each is {@code CreativeTabs}' to say, for both loaders. */
    private static void registerCreativeTabs() {
        for (var tab : com.devscafe.citymustgrow.common.item.CreativeTabs.values()) {
            Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tab.key(),
                    net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
                            .title(tab.title())
                            .icon(tab.icon())
                            .displayItems((parameters, output) -> output.acceptAll(tab.contents()))
                            .build());
        }
    }

    /** The market screen: offers go to the client, orders and the closing come back. */
    private static void registerMarket(CityMustGrow mod) {
        PayloadTypeRegistry.playS2C().register(MarketOffer.TYPE, MarketOffer.CODEC);
        PayloadTypeRegistry.playC2S().register(MarketOrder.TYPE, MarketOrder.CODEC);
        PayloadTypeRegistry.playC2S().register(MarketClose.TYPE, MarketClose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MarketOrder.TYPE,
                (payload, context) -> mod.onMarketOrder(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(MarketClose.TYPE,
                (payload, context) -> mod.onMarketClose(context.player()));
    }

    /** The requests screen: the state goes to the client, actions and the closing come back. */
    private static void registerRequests(CityMustGrow mod) {
        PayloadTypeRegistry.playS2C().register(RequestState.TYPE, RequestState.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestAction.TYPE, RequestAction.CODEC);
        PayloadTypeRegistry.playC2S().register(RequestClose.TYPE, RequestClose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RequestAction.TYPE,
                (payload, context) -> mod.onRequestAction(context.player(), payload));
        ServerPlayNetworking.registerGlobalReceiver(RequestClose.TYPE,
                (payload, context) -> mod.onRequestClose(context.player()));
        PayloadTypeRegistry.playS2C().register(VillagerCard.TYPE, VillagerCard.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.VillagerSays.TYPE,
                com.devscafe.citymustgrow.protocol.VillagerSays.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.QuestList.TYPE,
                com.devscafe.citymustgrow.protocol.QuestList.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.QuestAct.TYPE,
                com.devscafe.citymustgrow.protocol.QuestAct.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.PlayerSheetView.TYPE,
                com.devscafe.citymustgrow.protocol.PlayerSheetView.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.SheetAct.TYPE,
                com.devscafe.citymustgrow.protocol.SheetAct.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.SheetAct.TYPE,
                (payload, context) -> mod.onSheetAct(context.player(), payload));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.TavernTalk.TYPE,
                com.devscafe.citymustgrow.protocol.TavernTalk.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.ArmsView.TYPE,
                com.devscafe.citymustgrow.protocol.ArmsView.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.TavernAct.TYPE,
                com.devscafe.citymustgrow.protocol.TavernAct.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.TavernAct.TYPE,
                (payload, context) -> mod.onTavernAct(context.player(), payload));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.FormationState.TYPE,
                com.devscafe.citymustgrow.protocol.FormationState.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.FormationCommand.TYPE,
                com.devscafe.citymustgrow.protocol.FormationCommand.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.FormationCommand.TYPE,
                (payload, context) -> mod.onFormationCommand(context.player(), payload));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.ReadingView.TYPE,
                com.devscafe.citymustgrow.protocol.ReadingView.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.BookQuote.TYPE,
                com.devscafe.citymustgrow.protocol.BookQuote.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.QuestAct.TYPE,
                (payload, context) -> mod.onQuestAct(context.player(), payload));
        PayloadTypeRegistry.playC2S().register(VillagerAsk.TYPE, VillagerAsk.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(VillagerAsk.TYPE,
                (payload, context) -> mod.onVillagerAsk(context.player(), payload));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.GovernPanel.TYPE,
                com.devscafe.citymustgrow.protocol.GovernPanel.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.GovernAct.TYPE,
                com.devscafe.citymustgrow.protocol.GovernAct.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.GovernAct.TYPE,
                (payload, context) -> mod.onGovernAct(context.player(), payload));
    }

    /** The village HUD and book: status and book go to the client, the book request comes back. */
    private static void registerVillageInfo(CityMustGrow mod) {
        PayloadTypeRegistry.playS2C().register(VillageStatus.TYPE, VillageStatus.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.KingdomMap.TYPE,
                com.devscafe.citymustgrow.protocol.KingdomMap.CODEC);
        PayloadTypeRegistry.playS2C().register(VillageBook.TYPE, VillageBook.CODEC);
        PayloadTypeRegistry.playC2S().register(VillageSummaryRequest.TYPE, VillageSummaryRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(VillageSummaryRequest.TYPE,
                (payload, context) -> mod.onVillageSummaryRequest(context.player()));
        PayloadTypeRegistry.playC2S().register(BoardMarketRequest.TYPE, BoardMarketRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BoardMarketRequest.TYPE,
                (payload, context) -> mod.onBoardMarket(context.player()));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.CensusPanel.TYPE, com.devscafe.citymustgrow.protocol.CensusPanel.CODEC);
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.GarrisonPanel.TYPE, com.devscafe.citymustgrow.protocol.GarrisonPanel.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.GarrisonBranch.TYPE, com.devscafe.citymustgrow.protocol.GarrisonBranch.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.GarrisonBranch.TYPE,
                (payload, context) -> mod.onGarrisonBranch(context.player(), payload));
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.GarrisonHire.TYPE, com.devscafe.citymustgrow.protocol.GarrisonHire.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.GarrisonHire.TYPE,
                (payload, context) -> mod.onGarrisonHire(context.player(), payload));
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.CensusRequest.TYPE, com.devscafe.citymustgrow.protocol.CensusRequest.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.CensusRequest.TYPE,
                (payload, context) -> mod.onCensusRequest(context.player()));
        PayloadTypeRegistry.playS2C().register(BuildZones.TYPE, BuildZones.CODEC);
        PayloadTypeRegistry.playC2S().register(BuildZonesWatch.TYPE, BuildZonesWatch.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BuildZonesWatch.TYPE,
                (payload, context) -> mod.onBuildZonesWatch(context.player(), payload));
        PayloadTypeRegistry.playS2C().register(com.devscafe.citymustgrow.protocol.HandView.TYPE, com.devscafe.citymustgrow.protocol.HandView.CODEC);
        PayloadTypeRegistry.playC2S().register(com.devscafe.citymustgrow.protocol.HandAct.TYPE, com.devscafe.citymustgrow.protocol.HandAct.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(com.devscafe.citymustgrow.protocol.HandAct.TYPE,
                (payload, context) -> mod.onHandAct(context.player(), payload));
    }

    /**
     * Fabric has no channel versioning of its own: the version lives in the channel id, so a client
     * that cannot receive this build's {@link Handshake} lacks the mod or runs another version.
     */
    private static void registerConnection() {
        PayloadTypeRegistry.configurationS2C().register(Handshake.TYPE, Handshake.CODEC);
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            if (ServerConfigurationNetworking.canSend(handler, Handshake.TYPE)) {
                handler.addTask(new HandshakeTask());
            } else {
                handler.disconnect(ClientRequirement.missingClient());
            }
        });
    }
}
