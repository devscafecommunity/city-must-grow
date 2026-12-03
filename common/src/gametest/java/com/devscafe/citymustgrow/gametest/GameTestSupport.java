package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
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
    static VillagesSavedData villages(GameTestHelper helper) {
        return villages(helper.getLevel().getServer().overworld());
    }

    static VillagesSavedData villages(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
    }
}
