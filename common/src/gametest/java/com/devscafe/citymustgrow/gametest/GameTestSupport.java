package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Small helpers shared by the game tests. */
final class GameTestSupport {

    private GameTestSupport() {
    }

    /**
     * A survival player on a fake connection, as the deprecated {@code makeMockServerPlayerInLevel}
     * does. Take it away with {@code getPlayerList().remove(player)} when done.
     */
    static net.minecraft.server.level.ServerPlayer connectPlayer(GameTestHelper helper, String name) {
        var server = helper.getLevel().getServer();
        // With a player near, the census would people every test village around with villagers.
        com.devscafe.citymustgrow.common.CityMustGrow.running().flatMap(mod -> mod.runtime())
                .flatMap(runtime -> runtime.dimension(helper.getLevel().dimension()))
                .ifPresent(dimension -> dimension.census().stopWatching());
        var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), name), false);
        var player = new net.minecraft.server.level.ServerPlayer(server, helper.getLevel(), cookie.gameProfile(),
                cookie.clientInformation());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    /** Uses the village's chest as {@code player}, as a click on the block does; the menu they then hold. */
    static com.devscafe.citymustgrow.protocol.VillageChestMenu openVillageChest(
            GameTestHelper helper, net.minecraft.server.level.ServerPlayer player,
            com.devscafe.citymustgrow.core.village.Village village) {
        var chest = village.storehouse().orElseThrow().chest();
        var pos = new BlockPos(chest.x(), chest.y(), chest.z());
        helper.getLevel().getBlockState(pos).useWithoutItem(helper.getLevel(), player,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                        net.minecraft.core.Direction.UP, pos, false));
        if (player.containerMenu instanceof com.devscafe.citymustgrow.protocol.VillageChestMenu menu) {
            return menu;
        }
        throw helper.assertionException(net.minecraft.network.chat.Component.literal(
                "the village chest should open, the player holds " + player.containerMenu));
    }

    /** The menu slot (of the stock, or of the player's own) holding {@code item}; -1 with none. */
    static int slotHolding(com.devscafe.citymustgrow.protocol.VillageChestMenu menu, net.minecraft.world.item.Item item,
                           boolean stock) {
        return java.util.stream.IntStream.range(0, menu.slots.size())
                .filter(index -> menu.isStock(menu.slots.get(index)) == stock && menu.slots.get(index).getItem().is(item))
                .findFirst().orElse(-1);
    }

    /** A shift-click on the menu slot holding {@code item}, as the packet handler does it. */
    static void shiftClick(GameTestHelper helper, com.devscafe.citymustgrow.protocol.VillageChestMenu menu,
                           net.minecraft.server.level.ServerPlayer player, net.minecraft.world.item.Item item, boolean stock) {
        int slot = slotHolding(menu, item, stock);
        helper.assertTrue(slot >= 0, "the chest should show " + item + (stock ? " in the stock" : " in the inventory"));
        menu.clicked(slot, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
        menu.broadcastChanges();
    }

    /**
     * Before every test: villages here set no lectern or cartography table in their squares. Tests
     * run side by side, and a lectern gives a vanilla trade to an unemployed villager up to 48
     * blocks away: the woodcutter of the test next door would turn librarian. The square has its
     * own test, which furnishes it directly.
     */
    static void quietSquares(GameTestHelper helper) {
        com.devscafe.citymustgrow.common.CityMustGrow.running().flatMap(com.devscafe.citymustgrow.common.CityMustGrow::runtime)
                .ifPresent(runtime -> runtime.dimensions().forEach(dimension -> dimension.furnishSquares(false)));
    }

    /** Runs a command as the server console and returns Brigadier's result code. */
    static int execute(GameTestHelper helper, String command) {
        return execute(helper, command, helper.getLevel().getServer().createCommandSourceStack());
    }

    /** Runs a command as the console, but positioned at {@code pos} in the test's level. */
    static int executeAt(GameTestHelper helper, BlockPos pos, String command) {
        var source = helper.getLevel().getServer().createCommandSourceStack()
                .withLevel(helper.getLevel())
                .withPosition(Vec3.atCenterOf(pos));
        return execute(helper, command, source);
    }

    private static int execute(GameTestHelper helper, String command, CommandSourceStack source) {
        var server = helper.getLevel().getServer();
        try {
            return server.getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            throw helper.assertionException(Component.literal("/" + command + " failed: " + e.getMessage()));
        }
    }

    /** The live repository used by the running mod (the same instance the runtime ticks). */
    /**
     * One of the people (what every villager is now, decision vida-social-e-gente-propria §4) at
     * {@code relative}, as {@code helper.spawn(EntityType.VILLAGER, relative)} put a villager there.
     */
    static com.devscafe.citymustgrow.common.actor.Actor townsfolk(GameTestHelper helper, BlockPos relative) {
        var at = helper.absoluteVec(net.minecraft.world.phys.Vec3.atBottomCenterOf(relative));
        var person = unplacedTownsfolk(helper.getLevel());
        person.snapTo(at.x, at.y, at.z, 0, 0);
        helper.getLevel().addFreshEntity(person);
        return person;
    }

    /** One of the people, not yet in the world (as {@code EntityType.VILLAGER.create}). */
    static com.devscafe.citymustgrow.common.actor.Actor unplacedTownsfolk(ServerLevel level) {
        var person = new com.devscafe.citymustgrow.common.actor.Actor(com.devscafe.citymustgrow.common.actor.ActorType.get(), level);
        person.applyPersona(com.devscafe.citymustgrow.common.actor.Townsfolk.persona());
        return person;
    }

    /** {@code person} takes up {@code profession} at {@code tradeLevel} (as a villager's data was set). */
    static void trade(com.devscafe.citymustgrow.common.actor.Actor person,
                      net.minecraft.resources.ResourceKey<net.minecraft.world.entity.npc.villager.VillagerProfession> profession,
                      int tradeLevel) {
        person.setVillagerData(person.getVillagerData()
                .withProfession(com.devscafe.citymustgrow.common.actor.Townsfolk.profession(profession)).withLevel(tradeLevel));
    }

    static VillagesSavedData villages(GameTestHelper helper) {
        return villages(helper.getLevel().getServer().overworld());
    }

    static VillagesSavedData villages(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
    }

    /**
     * As if the village already had its founding garrison: tests about something else get no
     * guards or spotter turning up half a minute in (and left behind when the test cleans up).
     */
    static void garrisoned(GameTestHelper helper, Village village) {
        helper.getLevel().getDataStorage().computeIfAbsent(DefenseSavedData.TYPE)
                .markGarrisoned(village.id(), helper.getLevel().getGameTime());
    }
}
