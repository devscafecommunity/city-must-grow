package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;

/** Small helpers shared by the game tests. */
final class GameTestSupport {

    private GameTestSupport() {
    }

    /** Runs a command as the server console and returns Brigadier's result code. */
    static int execute(GameTestHelper helper, String command) {
        var server = helper.getLevel().getServer();
        try {
            return server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
        } catch (CommandSyntaxException e) {
            throw helper.assertionException(Component.literal("/" + command + " failed: " + e.getMessage()));
        }
    }

    /** The live repository used by the running mod (the same instance the runtime ticks). */
    static VillagesSavedData villages(GameTestHelper helper) {
        return helper.getLevel().getServer().overworld().getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
    }
}
