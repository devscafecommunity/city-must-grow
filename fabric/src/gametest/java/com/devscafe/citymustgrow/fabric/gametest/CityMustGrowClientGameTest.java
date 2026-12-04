package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.ProtocolVersion;
import java.util.Properties;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/**
 * A real client joins a real dedicated server, both running this build: the versioned handshake
 * must reach the client's session, and actors must render with their personas (screenshot in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand: guard, builder, settler).
 */
public final class CityMustGrowClientGameTest implements FabricClientGameTest {

    private static final int HANDSHAKE_TIMEOUT_TICKS = 200;

    @Override
    public void runTest(ClientGameTestContext context) {
        var properties = new Properties();
        properties.setProperty("level-type", "minecraft:flat");
        properties.setProperty("spawn-monsters", "false");
        try (var server = context.worldBuilder().createServer(properties);
             var connection = server.connect()) {
            connection.getClientWorld().waitForChunksRender();

            context.waitFor(client -> CityMustGrowFabricClient.client().session().connectedToCityMustGrow(),
                    HANDSHAKE_TIMEOUT_TICKS);
            int announced = CityMustGrowFabricClient.client().session().serverProtocol().orElseThrow();
            if (announced != ProtocolVersion.CURRENT) {
                throw new AssertionError("server announced protocol v" + announced + ", expected v" + ProtocolVersion.CURRENT);
            }

            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
            server.runCommand("execute as @a at @s positioned ~2 ~ ~4 run citymustgrow debug actor citymustgrow:guard");
            server.runCommand("execute as @a at @s positioned ~ ~ ~4 run citymustgrow debug actor citymustgrow:builder");
            server.runCommand("execute as @a at @s positioned ~-2 ~ ~4 run citymustgrow debug actor citymustgrow:settler");
            context.waitTicks(40);
            context.takeScreenshot("actors_guard_builder_settler");
            // Face the player for a look at heads, armor and held items.
            // Facing the camera (the top right corner is taken by toasts): guard left, settler right.
            server.runCommand("execute as @e[type=citymustgrow:actor] at @s run tp @s ~ ~ ~ facing entity @p eyes");
            context.waitTicks(20);
            context.takeScreenshot("actors_facing_the_player");
        }
    }
}
