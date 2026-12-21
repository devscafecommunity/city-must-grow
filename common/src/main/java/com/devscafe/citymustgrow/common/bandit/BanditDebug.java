package com.devscafe.citymustgrow.common.bandit;

import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug bandits odds|encounter|hut|raid} (decision bandidos-e-desvantagem §7):
 * the odds of the player now and the rule that spares them; a band met at once; a hideout raised
 * where the player stands; the nearest hideout raiding the nearest village at once.
 */
public final class BanditDebug {

    private static final String PREFIX = "[City Must Grow] ";

    private BanditDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Bandits bandits) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug").then(literal("bandits")
                        .then(literal("odds").executes(ctx -> odds(ctx, bandits)))
                        .then(literal("encounter").executes(ctx -> encounter(ctx, bandits)))
                        .then(literal("hut").executes(ctx -> hut(ctx, bandits)))
                        .then(literal("raid").executes(ctx -> raid(ctx, bandits))))));
    }

    private static int odds(CommandContext<CommandSourceStack> ctx, Bandits bandits) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var odds = bandits.odds(player);
        var traveller = bandits.traveller(player);
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + odds.spared().map(why -> "spared: " + why.name().toLowerCase(Locale.ROOT))
                .orElse(String.format(Locale.ROOT, "chance %.1f%% a check", odds.chance() * 100))
                + String.format(Locale.ROOT, "; party %d (strength %.0f), temptation %.2f, night %s, played %d days",
                traveller.party().count(), traveller.party().value(), traveller.valuables().temptation(), traveller.night(),
                traveller.playedDays())), false);
        return 1;
    }

    private static int encounter(CommandContext<CommandSourceStack> ctx, Bandits bandits) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var band = bandits.encounter(player);
        if (band.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "no ground behind you for a band"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + band.get().members().size() + " bandits behind you at "
                + band.get().home().toShortString()), false);
        return 1;
    }

    private static int hut(CommandContext<CommandSourceStack> ctx, Bandits bandits) {
        var source = ctx.getSource();
        var level = source.getLevel();
        var at = BlockPos.containing(source.getPosition()).below();
        var hut = bandits.hideouts().raise(level, at, at.asLong() ^ 0x6465_6275_6700_0000L);
        source.sendSuccess(() -> Component.literal(PREFIX + "a bandit hideout at " + hut.pos().toShortString()), false);
        return 1;
    }

    private static int raid(CommandContext<CommandSourceStack> ctx, Bandits bandits) {
        var source = ctx.getSource();
        var level = source.getLevel();
        var from = source.getPosition();
        var hut = Bandits.data(level).standing().stream()
                .min(Comparator.comparingDouble(found -> found.pos().distToCenterSqr(from)));
        var village = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .min(Comparator.comparingDouble((Village found) -> Math.hypot(found.site().center().x() - from.x,
                        found.site().center().z() - from.z)));
        if (hut.isEmpty() || village.isEmpty()) {
            source.sendFailure(Component.literal(PREFIX + "a raid needs a standing hideout and a village"));
            return 0;
        }
        var band = bandits.hideouts().raid(level, hut.get(), village.get());
        source.sendSuccess(() -> Component.literal(PREFIX + band.map(found -> found.members().size()).orElse(0) + " raiders at "
                + village.get().name()), false);
        return band.isPresent() ? 1 : 0;
    }
}
