package com.devscafe.citymustgrow.neoforge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.contract.ContractBlocks;
import com.devscafe.citymustgrow.common.defense.StrategistTableBlocks;
import com.devscafe.citymustgrow.common.contract.ContractEntity;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.common.worldgen.GeneratedVillages;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import com.devscafe.citymustgrow.common.actor.PersonaReloadListener;
import com.devscafe.citymustgrow.common.connection.HandshakeTask;
import com.devscafe.citymustgrow.common.content.ContentReloadListener;
import com.devscafe.citymustgrow.common.request.RequestReloadListener;
import com.devscafe.citymustgrow.common.trade.PriceReloadListener;
import com.devscafe.citymustgrow.protocol.BuildZones;
import com.devscafe.citymustgrow.protocol.ContractMenu;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import com.devscafe.citymustgrow.protocol.BuildZonesWatch;
import com.devscafe.citymustgrow.protocol.Handshake;
import com.devscafe.citymustgrow.protocol.MarketClose;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.protocol.RequestClose;
import com.devscafe.citymustgrow.protocol.RequestState;
import com.devscafe.citymustgrow.protocol.ProtocolVersion;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillageSummaryRequest;
import com.devscafe.citymustgrow.protocol.BoardMarketRequest;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.TradeMenu;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;
import com.devscafe.citymustgrow.protocol.VillageChestSearch;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/** NeoForge bootstrap: forwards NeoForge events to the shared composition root. */
@Mod(CityMustGrowApi.MOD_ID)
public final class CityMustGrowNeoForge {

    public CityMustGrowNeoForge(IEventBus modBus) {
        var mod = new CityMustGrow(new NeoForgePlatform());
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(ServerStartedEvent.class, event -> mod.onServerStarted(event.getServer()));
        bus.addListener(ServerStoppedEvent.class, event -> mod.onServerStopped());
        bus.addListener(ServerTickEvent.Post.class, event -> mod.onServerTick(event.getServer()));
        bus.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, event -> {
            if (!event.getLevel().isClientSide()) {
                mod.onEntityLoad(event.getEntity());
            }
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, event -> {
            if (!event.getEntity().level().isClientSide()) {
                mod.onLivingHurt(event.getEntity(), event.getSource(), event.getNewDamage());
            }
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class, event -> {
            if (!event.getEntity().level().isClientSide() && !mod.allowDamage(event.getEntity(), event.getSource())) {
                event.setCanceled(true);
            }
        });
        bus.addListener(net.neoforged.neoforge.event.entity.living.LivingDeathEvent.class, event -> {
            if (!event.getEntity().level().isClientSide()) {
                mod.onLivingDeath(event.getEntity(), event.getSource());
            }
        });
        bus.addListener(RegisterCommandsEvent.class, event -> mod.registerCommands(event.getDispatcher(),
                event.getBuildContext()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(ContentReloadListener.ID, mod.reloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(PriceReloadListener.ID, mod.priceReloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(RequestReloadListener.ID, mod.requestReloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(PersonaReloadListener.ID, mod.personaReloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(com.devscafe.citymustgrow.common.tavern.Companions.ID, mod.companionReloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(com.devscafe.citymustgrow.common.tavern.Visitors.ID, mod.visitorReloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(com.devscafe.citymustgrow.common.reading.Books.ID, new com.devscafe.citymustgrow.common.reading.Books()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(com.devscafe.citymustgrow.common.profession.OwnTradesReloadListener.ID,
                        mod.offersReloadListener()));
        bus.addListener(AddServerReloadListenersEvent.class,
                event -> event.addListener(com.devscafe.citymustgrow.common.weapon.WeaponReloadListener.ID,
                        mod.weaponReloadListener()));
        registerPilgrimsGarb(modBus);
        registerWeaponsAndTabs(modBus);
        bus.addListener(PlayerInteractEvent.EntityInteract.class, event -> {
            var result = mod.onEntityUse(event.getEntity(), event.getHand(), event.getTarget());
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(result);
            }
        });
        bus.addListener(PlayerInteractEvent.LeftClickBlock.class, event -> {
            if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START
                    && mod.onBlockAttack(event.getEntity(), event.getHand(), event.getPos()) != InteractionResult.PASS) {
                event.setCanceled(true);
            }
        });
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, event -> {
            var result = mod.onBlockUse(event.getEntity(), event.getHand(), event.getPos());
            if (result != InteractionResult.PASS) {
                event.setCanceled(true);
                event.setCancellationResult(result);
            }
        });
        registerConnection(modBus, mod);
        registerActor(modBus);
        registerContract(modBus);
        registerGeneratedVillages(modBus);
        registerVillageChest(modBus);
        registerKingdomMap(modBus);
        registerIdentityTag(modBus);
        registerRightToRule(modBus);
        registerCartographersHand(modBus);
        registerCaravanMaster(modBus);
        registerBooks(modBus);
        registerArms(modBus);
        registerCommerce(modBus);
        registerStrategistTable(modBus);
        registerBuildersTable(modBus);
        registerVillageBoard(modBus);
        registerTradingDesk(modBus);
        registerOwnProfessions(modBus);
    }

    /**
     * The mod's own trades (decision oficios-proprios): each one's workstation block and item, its job
     * site and its profession, in the order the registries open; the workstations in the mod's
     * own tabs.
     */
    private static void registerOwnProfessions(IEventBus modBus) {
        var professions = com.devscafe.citymustgrow.common.profession.OwnProfession.values();
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                for (var own : professions) {
                    var block = own.createBlock();
                    helper.register(own.blockKey(), block);
                    own.bind(block);
                }
            });
            event.register(Registries.ITEM, helper -> {
                for (var own : professions) {
                    helper.register(own.itemKey(), own.createItem(own.block()));
                }
            });
            event.register(Registries.POINT_OF_INTEREST_TYPE, helper -> {
                for (var own : professions) {
                    helper.register(own.poiKey(), own.createPoi(own.block()));
                }
            });
            event.register(Registries.VILLAGER_PROFESSION, helper -> {
                for (var own : professions) {
                    helper.register(own.professionKey(), own.createProfession());
                }
            });
        });
    }

    /** The villages the world generates: ours, under vanilla's names (decision geracao-de-vilas). */
    private static void registerGeneratedVillages(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.STRUCTURE_TYPE, helper -> {
                var type = GeneratedVillages.createType();
                helper.register(GeneratedVillages.TYPE_KEY, type);
                GeneratedVillages.bind(type);
            });
            event.register(Registries.STRUCTURE_PIECE, helper -> {
                var piece = GeneratedVillages.createHallPiece();
                helper.register(GeneratedVillages.HALL_KEY, piece);
                GeneratedVillages.bind(piece);
                var building = GeneratedVillages.createBuildingPiece();
                helper.register(GeneratedVillages.BUILDING_KEY, building);
                GeneratedVillages.bindBuilding(building);
                var way = GeneratedVillages.createWayPiece();
                helper.register(GeneratedVillages.WAY_KEY, way);
                GeneratedVillages.bindWay(way);
            });
        });
    }

    /** The contract block, its item and its block entity type, in the order the registries open. */
    private static void registerContract(IEventBus modBus) {
        var block = new Block[1];
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                block[0] = ContractBlocks.createBlock();
                helper.register(ContractBlocks.BLOCK_KEY, block[0]);
            });
            event.register(Registries.ITEM, helper -> helper.register(ContractBlocks.ITEM_KEY, ContractBlocks.createItem(block[0])));
            event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
                var type = new BlockEntityType<>(ContractEntity::new, java.util.Set.of(block[0]));
                helper.register(ContractBlocks.ENTITY_KEY, type);
                ContractBlocks.bind(block[0], type);
            });
            event.register(Registries.MENU, helper -> {
                var menu = new MenuType<>(ContractMenu::new, FeatureFlags.VANILLA_SET);
                helper.register(ContractMenu.KEY, menu);
                ContractMenu.bind(menu);
            });
        });
    }

    /** The trading desk, its item, the merchant's job site and the merchant's profession. */
    private static void registerTradingDesk(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                var desk = com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createBlock();
                helper.register(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.BLOCK_KEY, desk);
                com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.bind(desk);
            });
            event.register(Registries.ITEM, helper -> helper.register(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.ITEM_KEY, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createItem(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.block())));
            event.register(Registries.POINT_OF_INTEREST_TYPE, helper -> helper.register(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.POI_KEY, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createPoi(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.block())));
            event.register(Registries.VILLAGER_PROFESSION, helper -> helper.register(com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.PROFESSION_KEY, com.devscafe.citymustgrow.common.trade.TradingDeskBlocks.createProfession()));
        });
    }

    /** The village board block and its item. */
    private static void registerVillageBoard(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                var board = com.devscafe.citymustgrow.common.info.VillageBoardBlocks.createBlock();
                helper.register(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.BLOCK_KEY, board);
                com.devscafe.citymustgrow.common.info.VillageBoardBlocks.bind(board);
            });
            event.register(Registries.ITEM, helper -> helper.register(com.devscafe.citymustgrow.common.info.VillageBoardBlocks.ITEM_KEY,
                    com.devscafe.citymustgrow.common.info.VillageBoardBlocks.createItem(
                            com.devscafe.citymustgrow.common.info.VillageBoardBlocks.block())));
        });
    }

    /** The builder's table block and its item. */
    private static void registerBuildersTable(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                var table = com.devscafe.citymustgrow.common.building.BuildersTableBlocks.createBlock();
                helper.register(com.devscafe.citymustgrow.common.building.BuildersTableBlocks.BLOCK_KEY, table);
                com.devscafe.citymustgrow.common.building.BuildersTableBlocks.bind(table);
            });
            event.register(Registries.ITEM, helper -> helper.register(com.devscafe.citymustgrow.common.building.BuildersTableBlocks.ITEM_KEY,
                    com.devscafe.citymustgrow.common.building.BuildersTableBlocks.createItem(
                            com.devscafe.citymustgrow.common.building.BuildersTableBlocks.block())));
        });
    }

    /** The strategist's table block and its item. */
    private static void registerStrategistTable(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                var table = StrategistTableBlocks.createBlock();
                helper.register(StrategistTableBlocks.BLOCK_KEY, table);
                StrategistTableBlocks.bind(table);
            });
            event.register(Registries.ITEM, helper -> helper.register(StrategistTableBlocks.ITEM_KEY,
                    StrategistTableBlocks.createItem(StrategistTableBlocks.block())));
        });
    }

    /**
     * Weapons by parts (decision forja-e-armas): the stack's component and the one item that carries
     * it; and the mod's own creative tabs, whose contents {@code CreativeTabs} says for both loaders.
     */
    private static void registerWeaponsAndTabs(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.DATA_COMPONENT_TYPE, helper -> {
                var type = com.devscafe.citymustgrow.common.weapon.WeaponComponent.create();
                helper.register(com.devscafe.citymustgrow.common.weapon.WeaponComponent.ID, type);
                com.devscafe.citymustgrow.common.weapon.WeaponComponent.bind(type);
            });
            event.register(Registries.ITEM, helper -> {
                var item = com.devscafe.citymustgrow.common.weapon.WeaponItem.create();
                helper.register(com.devscafe.citymustgrow.common.weapon.WeaponItem.KEY, item);
                com.devscafe.citymustgrow.common.weapon.WeaponItem.bind(item);
            });
            // The forge (phase 2): its stations, the metal on its way, the tools and the bench's menu.
            event.register(Registries.DATA_COMPONENT_TYPE, helper ->
                    com.devscafe.citymustgrow.common.forge.ForgeContent.components((id, type) -> register(helper, id, type)));
            event.register(Registries.BLOCK, helper -> com.devscafe.citymustgrow.common.forge.ForgeContent.blocks(helper::register));
            event.register(Registries.ITEM, helper -> com.devscafe.citymustgrow.common.forge.ForgeContent.items(helper::register));
            event.register(Registries.BLOCK_ENTITY_TYPE, helper -> {
                var type = new BlockEntityType<>(com.devscafe.citymustgrow.common.forge.StationBlockEntity::new,
                        java.util.Set.copyOf(com.devscafe.citymustgrow.common.forge.ForgeContent.holdingBlocks()));
                helper.register(com.devscafe.citymustgrow.common.forge.ForgeContent.ENTITY_KEY, type);
                com.devscafe.citymustgrow.common.forge.ForgeContent.bind(type);
            });
            event.register(Registries.MENU, helper -> {
                var menu = new MenuType<>(com.devscafe.citymustgrow.protocol.ArmourersBenchMenu::new, FeatureFlags.VANILLA_SET);
                helper.register(com.devscafe.citymustgrow.protocol.ArmourersBenchMenu.KEY, menu);
                com.devscafe.citymustgrow.protocol.ArmourersBenchMenu.bind(menu);
            });
            event.register(Registries.CREATIVE_MODE_TAB, helper -> {
                for (var tab : com.devscafe.citymustgrow.common.item.CreativeTabs.values()) {
                    helper.register(tab.key(), net.minecraft.world.item.CreativeModeTab.builder()
                            .title(tab.title())
                            .icon(tab.icon())
                            .displayItems((parameters, output) -> output.acceptAll(tab.contents()))
                            .build());
                }
            });
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> void register(net.neoforged.neoforge.registries.RegisterEvent.RegisterHelper<T> helper,
                                     net.minecraft.resources.Identifier id, Object value) {
        helper.register(id, (T) value);
    }

    private static void registerKingdomMap(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> {
            var item = com.devscafe.citymustgrow.common.map.KingdomMapItem.create();
            helper.register(com.devscafe.citymustgrow.common.map.KingdomMapItem.KEY, item);
            com.devscafe.citymustgrow.common.map.KingdomMapItem.bind(item);
        }));
    }

    /** The Right to Rule (decision direito-de-reinar): the charter, in the tools tab. */
    private static void registerRightToRule(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> {
            var item = com.devscafe.citymustgrow.common.governance.RightToRuleItem.create();
            helper.register(com.devscafe.citymustgrow.common.governance.RightToRuleItem.KEY, item);
            com.devscafe.citymustgrow.common.governance.RightToRuleItem.bind(item);
        }));
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(com.devscafe.citymustgrow.common.governance.RightToRuleItem.get());
            }
        });
    }

    private static void registerIdentityTag(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> {
            var item = com.devscafe.citymustgrow.common.sheet.IdentityTagItem.create();
            helper.register(com.devscafe.citymustgrow.common.sheet.IdentityTagItem.KEY, item);
            com.devscafe.citymustgrow.common.sheet.IdentityTagItem.bind(item);
        }));
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(com.devscafe.citymustgrow.common.sheet.IdentityTagItem.get());
            }
        });
    }

    /** The Cartographer's Hand (decision mao-do-cartografo): the item and its place in the creative tabs. */
    private static void registerCartographersHand(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> {
            var item = com.devscafe.citymustgrow.common.cartography.CartographersHandItem.create();
            helper.register(com.devscafe.citymustgrow.common.cartography.CartographersHandItem.KEY, item);
            com.devscafe.citymustgrow.common.cartography.CartographersHandItem.bind(item);
        }));
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(com.devscafe.citymustgrow.common.cartography.CartographersHandItem.get());
            }
        });
    }

    /** The caravan master (decision mestre-da-caravana): the item, its place in the tools' tab and the companion gear menu. */
    private static void registerCaravanMaster(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.ITEM, helper -> {
                var item = com.devscafe.citymustgrow.common.party.CaravanMasterItem.create();
                helper.register(com.devscafe.citymustgrow.common.party.CaravanMasterItem.KEY, item);
                com.devscafe.citymustgrow.common.party.CaravanMasterItem.bind(item);
            });
            event.register(Registries.MENU, helper -> {
                var menu = new MenuType<>(com.devscafe.citymustgrow.protocol.CompanionGearMenu::new, FeatureFlags.VANILLA_SET);
                helper.register(com.devscafe.citymustgrow.protocol.CompanionGearMenu.KEY, menu);
                com.devscafe.citymustgrow.protocol.CompanionGearMenu.bind(menu);
            });
        });
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(com.devscafe.citymustgrow.common.party.CaravanMasterItem.get());
            }
        });
    }

    /** Skill books (decision livros): what a book carries, the book item and its place in the creative tabs. */
    private static void registerBooks(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.DATA_COMPONENT_TYPE, helper -> {
                var book = com.devscafe.citymustgrow.common.reading.BookComponents.createBook();
                var bookmark = com.devscafe.citymustgrow.common.reading.BookComponents.createBookmark();
                helper.register(com.devscafe.citymustgrow.common.reading.BookComponents.BOOK_ID, book);
                helper.register(com.devscafe.citymustgrow.common.reading.BookComponents.BOOKMARK_ID, bookmark);
                com.devscafe.citymustgrow.common.reading.BookComponents.bind(book, bookmark);
            });
            event.register(Registries.ITEM, helper -> {
                var item = com.devscafe.citymustgrow.common.reading.SkillBookItem.create();
                helper.register(com.devscafe.citymustgrow.common.reading.SkillBookItem.KEY, item);
                com.devscafe.citymustgrow.common.reading.SkillBookItem.bind(item);
            });
        });
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(com.devscafe.citymustgrow.common.reading.SkillBookItem.get());
            }
        });
    }

    /** The trades (decision comercios): the goods of no use but their worth, the horse deed, their creative tabs. */
    private static void registerCommerce(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> {
            com.devscafe.citymustgrow.common.commerce.LuxuryItems.all().forEach(good -> {
                var item = good.create();
                helper.register(good.key(), item);
                com.devscafe.citymustgrow.common.commerce.LuxuryItems.bind(good, item);
            });
            var deed = com.devscafe.citymustgrow.common.commerce.HorseDeedItem.create();
            helper.register(com.devscafe.citymustgrow.common.commerce.HorseDeedItem.KEY, deed);
            com.devscafe.citymustgrow.common.commerce.HorseDeedItem.bind(deed);
        }));
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.INGREDIENTS)) {
                com.devscafe.citymustgrow.common.commerce.LuxuryItems.items().forEach(event::accept);
            }
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.TOOLS_AND_UTILITIES)) {
                event.accept(com.devscafe.citymustgrow.common.commerce.HorseDeedItem.get());
            }
        });
    }

    /** The weapons (decision armas-e-maos): the items of the table, the thrown javelin, the combat tab. */
    private static void registerArms(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.ITEM, helper -> com.devscafe.citymustgrow.common.arms.WeaponItems.all().forEach(weapon -> {
                var item = weapon.create();
                helper.register(weapon.key(), item);
                com.devscafe.citymustgrow.common.arms.WeaponItems.bind(weapon, item);
            }));
            event.register(Registries.ENTITY_TYPE, helper -> {
                var type = com.devscafe.citymustgrow.common.arms.ThrownJavelin.create();
                helper.register(com.devscafe.citymustgrow.common.arms.ThrownJavelin.KEY, type);
                com.devscafe.citymustgrow.common.arms.ThrownJavelin.bind(type);
            });
        });
        modBus.addListener(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent.class, event -> {
            if (event.getTabKey().equals(net.minecraft.world.item.CreativeModeTabs.COMBAT)) {
                com.devscafe.citymustgrow.common.arms.WeaponItems.items().forEach(event::accept);
            }
        });
    }

    /** The Veste de Peregrino (decision itens-do-mod): one armour material, four items. */
    private static void registerPilgrimsGarb(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ITEM, helper -> {
            var hood = com.devscafe.citymustgrow.common.item.Wearables.createHood();
            var cloak = com.devscafe.citymustgrow.common.item.Wearables.createCloak();
            var leggings = com.devscafe.citymustgrow.common.item.Wearables.createLeggings();
            var boots = com.devscafe.citymustgrow.common.item.Wearables.createBoots();
            helper.register(com.devscafe.citymustgrow.common.item.Wearables.HOOD_KEY, hood);
            helper.register(com.devscafe.citymustgrow.common.item.Wearables.CLOAK_KEY, cloak);
            helper.register(com.devscafe.citymustgrow.common.item.Wearables.LEGGINGS_KEY, leggings);
            helper.register(com.devscafe.citymustgrow.common.item.Wearables.BOOTS_KEY, boots);
            com.devscafe.citymustgrow.common.item.Wearables.bind(hood, cloak, leggings, boots);
        }));
    }

    private static void registerVillageChest(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> {
            event.register(Registries.BLOCK, helper -> {
                var chest = VillageChestBlocks.createBlock();
                helper.register(VillageChestBlocks.BLOCK_KEY, chest);
                VillageChestBlocks.bind(chest);
            });
            event.register(Registries.ITEM, helper -> helper.register(VillageChestBlocks.ITEM_KEY,
                    VillageChestBlocks.createItem(VillageChestBlocks.block())));
            event.register(Registries.MENU, helper -> {
                var menu = new MenuType<>(VillageChestMenu::new, FeatureFlags.VANILLA_SET);
                helper.register(VillageChestMenu.KEY, menu);
                VillageChestMenu.bind(menu);
                var trade = new MenuType<>(TradeMenu::new, FeatureFlags.VANILLA_SET);
                helper.register(TradeMenu.KEY, trade);
                TradeMenu.bind(trade);
            });
        });
    }

    /** The entity type can only be built inside NeoForge's registration window. */
    private static void registerActor(IEventBus modBus) {
        modBus.addListener(RegisterEvent.class, event -> event.register(Registries.ENTITY_TYPE, helper -> {
            var type = ActorType.create();
            helper.register(ActorType.KEY, type);
            ActorType.bind(type);
        }));
        modBus.addListener(EntityAttributeCreationEvent.class,
                event -> event.put(ActorType.get(), Actor.createAttributes().build()));
    }

    /**
     * NeoForge refuses, during negotiation, clients without a non-optional channel of this mod or on
     * another {@code versioned} version, with its own message; the task then announces the server.
     */
    private static void registerConnection(IEventBus modBus, CityMustGrow mod) {
        // Client handlers live in CityMustGrowNeoForgeClient (RegisterClientPayloadHandlersEvent).
        modBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar(CityMustGrowApi.MOD_ID)
                .versioned(Integer.toString(ProtocolVersion.CURRENT))
                .configurationToClient(Handshake.TYPE, Handshake.CODEC)
                .playToClient(VillageStatus.TYPE, VillageStatus.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.KingdomMap.TYPE, com.devscafe.citymustgrow.protocol.KingdomMap.CODEC)
                .playToClient(VillageBook.TYPE, VillageBook.CODEC)
                .playToServer(VillageSummaryRequest.TYPE, VillageSummaryRequest.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onVillageSummaryRequest(player);
                    }
                })
                .playToServer(BoardMarketRequest.TYPE, BoardMarketRequest.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onBoardMarket(player);
                    }
                })
                .playToClient(com.devscafe.citymustgrow.protocol.CensusPanel.TYPE, com.devscafe.citymustgrow.protocol.CensusPanel.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.GarrisonPanel.TYPE, com.devscafe.citymustgrow.protocol.GarrisonPanel.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.GarrisonBranch.TYPE, com.devscafe.citymustgrow.protocol.GarrisonBranch.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onGarrisonBranch(player, payload);
                    }
                })
                .playToServer(com.devscafe.citymustgrow.protocol.GarrisonHire.TYPE, com.devscafe.citymustgrow.protocol.GarrisonHire.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onGarrisonHire(player, payload);
                    }
                })
                .playToServer(com.devscafe.citymustgrow.protocol.CensusRequest.TYPE, com.devscafe.citymustgrow.protocol.CensusRequest.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onCensusRequest(player);
                    }
                })
                .playToClient(BuildZones.TYPE, BuildZones.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.HandView.TYPE, com.devscafe.citymustgrow.protocol.HandView.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.HandAct.TYPE, com.devscafe.citymustgrow.protocol.HandAct.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onHandAct(player, payload);
                    }
                })
                .playToServer(BuildZonesWatch.TYPE, BuildZonesWatch.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onBuildZonesWatch(player, payload);
                    }
                })
                .playToClient(MarketOffer.TYPE, MarketOffer.CODEC)
                .playToServer(VillageChestSearch.TYPE, VillageChestSearch.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onVillageChestSearch(player, payload);
                    }
                })
                .playToServer(MarketOrder.TYPE, MarketOrder.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onMarketOrder(player, payload);
                    }
                })
                .playToServer(MarketClose.TYPE, MarketClose.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onMarketClose(player);
                    }
                })
                .playToClient(RequestState.TYPE, RequestState.CODEC)
                .playToServer(RequestAction.TYPE, RequestAction.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onRequestAction(player, payload);
                    }
                })
                .playToServer(RequestClose.TYPE, RequestClose.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onRequestClose(player);
                    }
                })
                .playToClient(VillagerCard.TYPE, VillagerCard.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.VillagerSays.TYPE, com.devscafe.citymustgrow.protocol.VillagerSays.CODEC)
                .playToServer(VillagerAsk.TYPE, VillagerAsk.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        mod.onVillagerAsk(player, payload);
                    }
                })
                .playToClient(com.devscafe.citymustgrow.protocol.QuestList.TYPE, com.devscafe.citymustgrow.protocol.QuestList.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.QuestAct.TYPE, com.devscafe.citymustgrow.protocol.QuestAct.CODEC,
                        (payload, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                mod.onQuestAct(player, payload);
                            }
                        })
                .playToClient(com.devscafe.citymustgrow.protocol.PlayerSheetView.TYPE, com.devscafe.citymustgrow.protocol.PlayerSheetView.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.ArmsView.TYPE, com.devscafe.citymustgrow.protocol.ArmsView.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.SheetAct.TYPE, com.devscafe.citymustgrow.protocol.SheetAct.CODEC,
                        (payload, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                mod.onSheetAct(player, payload);
                            }
                        })
                .playToClient(com.devscafe.citymustgrow.protocol.TavernTalk.TYPE, com.devscafe.citymustgrow.protocol.TavernTalk.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.TavernAct.TYPE, com.devscafe.citymustgrow.protocol.TavernAct.CODEC,
                        (payload, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                mod.onTavernAct(player, payload);
                            }
                        })
                .playToClient(com.devscafe.citymustgrow.protocol.FormationState.TYPE, com.devscafe.citymustgrow.protocol.FormationState.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.FormationCommand.TYPE, com.devscafe.citymustgrow.protocol.FormationCommand.CODEC,
                        (payload, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                mod.onFormationCommand(player, payload);
                            }
                        })
                .playToClient(com.devscafe.citymustgrow.protocol.ReadingView.TYPE, com.devscafe.citymustgrow.protocol.ReadingView.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.BookQuote.TYPE, com.devscafe.citymustgrow.protocol.BookQuote.CODEC)
                .playToClient(com.devscafe.citymustgrow.protocol.GovernPanel.TYPE, com.devscafe.citymustgrow.protocol.GovernPanel.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.GovernAct.TYPE, com.devscafe.citymustgrow.protocol.GovernAct.CODEC,
                        (payload, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                mod.onGovernAct(player, payload);
                            }
                        })
                .playToClient(com.devscafe.citymustgrow.protocol.PartyView.TYPE, com.devscafe.citymustgrow.protocol.PartyView.CODEC)
                .playToServer(com.devscafe.citymustgrow.protocol.PartyAct.TYPE, com.devscafe.citymustgrow.protocol.PartyAct.CODEC,
                        (payload, context) -> {
                            if (context.player() instanceof ServerPlayer player) {
                                mod.onPartyAct(player, payload);
                            }
                        }));
        modBus.addListener(RegisterConfigurationTasksEvent.class, event -> event.register(new HandshakeTask()));
    }
}
