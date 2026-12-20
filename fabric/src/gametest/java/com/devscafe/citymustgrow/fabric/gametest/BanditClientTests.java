package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.map.KingdomMapScreen;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.bandit.Band;
import com.devscafe.citymustgrow.common.bandit.BanditSavedData;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/**
 * Bandits as the player sees them (decision bandidos-e-desvantagem): a band met on the road that
 * calls for the purse, a hideout in the world, and the hideout on the kingdom's map. Screenshots in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class BanditClientTests {

    private static final int TIMEOUT_TICKS = 600;

    private BanditClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("time set noon");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
        context.waitTicks(5);
        // A band met a few steps ahead of the player, who carries nothing worth the fight to them.
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 6_000, 4));
            var ahead = player.blockPosition().offset(0, 0, 9);
            CityMustGrow.running().orElseThrow().bandits().encounter(player, ahead)
                    .orElseThrow(() -> new AssertionError("no band was met"));
        });
        // The server is asked from this thread, a tick at a time, until the band has made up its mind.
        boolean decided = false;
        for (int tick = 0; tick < TIMEOUT_TICKS && !decided; tick++) {
            context.waitTick();
            decided = server.computeOnServer(minecraft -> {
                var player = minecraft.getPlayerList().getPlayers().getFirst();
                return CityMustGrow.running().orElseThrow().bandits().bandOf(player.getUUID()).map(Band::phase)
                        .filter(phase -> phase != Band.Phase.APPROACH).isPresent();
            });
        }
        if (!decided) {
            throw new AssertionError("the band met never made up its mind");
        }
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("bandits_encounter");
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            CityMustGrow.running().orElseThrow().bandits().bandOf(player.getUUID()).ifPresent(band -> band.members().forEach(Actor::discard));
        });

        // A hideout raised a little way off, seen from outside its door.
        long key = server.computeOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var ground = player.blockPosition().offset(-24, -1, 30);
            var hut = CityMustGrow.running().orElseThrow().bandits().hideouts().raise(level, ground, ground.asLong() ^ 0x636C_6965L);
            var door = com.devscafe.citymustgrow.common.bandit.Hideouts.door(level, hut);
            player.teleportTo(door.getX() + 3.5, door.getY(), door.getZ() + 9.5);
            return hut.key();
        });
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 160 15");
        context.waitTicks(40);
        context.takeScreenshot("bandit_hut_in_world");

        // The hideout on the kingdom's map, sent by the server itself.
        server.runCommand("give @a citymustgrow:kingdom_map");
        var state = CityMustGrowFabricClient.client().maps().state();
        context.waitFor(client -> state.map().parties().stream().anyMatch(party -> party.kind().equals(Bandits.HUT_PARTY)), TIMEOUT_TICKS);
        context.setScreen(() -> new KingdomMapScreen(CityMustGrowFabricClient.client().maps()));
        context.waitTicks(3);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LEGEND));
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(5);
        context.takeScreenshot("bandit_hut_on_the_map_legend");
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LAYERS));
        context.waitTicks(3);
        context.takeScreenshot("bandit_hut_on_the_map");
        context.setScreen(() -> null);

        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var bandits = CityMustGrow.running().orElseThrow().bandits();
            Bandits.data(level).hut(key).ifPresent(hut -> Bandits.data(level).put(hut.with(BanditSavedData.HutState.CLEARED)));
            bandits.bands().forEach(band -> band.members().forEach(Actor::discard));
            level.getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(96), Bandits::bandit).forEach(Actor::discard);
            player.teleportTo(player.getX(), player.getY(), player.getZ() - 30);
        });
        server.runCommand("clear @a");
        context.waitTicks(5);
    }
}
