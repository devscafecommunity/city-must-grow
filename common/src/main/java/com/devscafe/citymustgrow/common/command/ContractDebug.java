package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.contract.ContractEntity;
import com.devscafe.citymustgrow.common.contract.ContractSavedData;
import com.devscafe.citymustgrow.core.contract.ContractBook;
import com.devscafe.citymustgrow.core.contract.ContractLease;
import com.devscafe.citymustgrow.core.contract.ContractTerms;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.protocol.ContractMenu;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;

/**
 * {@code /citymustgrow debug contracts} (R1.24): every contract of the server, one line each: its id,
 * whether it stands or is suspended, where, whose, its level and XP, the days left on its lease and,
 * when its block is loaded, why it is not trading. Registered on its own; Brigadier merges it into the
 * {@code /citymustgrow debug} tree.
 */
public final class ContractDebug {

    private static final String PREFIX = "[City Must Grow] ";

    private ContractDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .then(literal("contracts").executes(ContractDebug::list))));
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        var server = context.getSource().getServer();
        var book = ContractSavedData.of(server).book();
        long day = server.overworld().getGameTime() / GameTime.TICKS_PER_DAY;
        var sites = book.sites();
        if (sites.isEmpty()) {
            context.getSource().sendSuccess(() -> Component.literal(PREFIX + "no contracts"), false);
            return 0;
        }
        var lines = sites.entrySet().stream()
                .map(entry -> line(server, entry.getKey(), entry.getValue(), book.terms(entry.getKey()), day))
                .toList();
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + sites.size() + " contracts (day " + day + "):\n"
                + String.join("\n", lines)), false);
        return sites.size();
    }

    private static String line(MinecraftServer server, UUID id, ContractBook.Site site, ContractTerms terms, long day) {
        var pos = site.pos();
        String state = terms.suspended() ? "suspended since day " + terms.suspendedSinceDay() : "standing";
        String pause = terms.suspended() ? "" : " " + pause(server, id, site);
        return "%s %s at %s %d %d %d owner=%s village=%s level=%d xp=%d lease=%dd%s".formatted(
                id.toString().substring(0, 8), state, site.dimension(), pos.x(), pos.y(), pos.z(),
                site.owner().toString().substring(0, 8),
                site.village().map(village -> village.value().toString().substring(0, 8)).orElse("-"),
                terms.level(), terms.xp(), ContractLease.daysLeft(terms, day), pause);
    }

    /** Why the loaded contract is not trading; "unloaded" when its block is not loaded. */
    private static String pause(MinecraftServer server, UUID id, ContractBook.Site site) {
        var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(site.dimension())));
        var pos = new BlockPos(site.pos().x(), site.pos().y(), site.pos().z());
        if (level == null || !level.isLoaded(pos)) {
            return "unloaded";
        }
        if (level.getBlockEntity(pos) instanceof ContractEntity contract && contract.contractId().equals(id)) {
            var reason = ContractMenu.Pause.of(contract.viewValue(ContractMenu.PAUSE));
            return "pause=" + reason.name().toLowerCase(Locale.ROOT) + " trades="
                    + contract.viewValue(ContractMenu.TRADES) + "/" + contract.viewValue(ContractMenu.DAILY);
        }
        return "missing";
    }
}
