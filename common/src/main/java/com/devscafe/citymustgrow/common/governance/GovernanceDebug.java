package com.devscafe.citymustgrow.common.governance;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.governance.Reign;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /citymustgrow debug realm show|found|contentment <n>|day} (decision direito-de-reinar §8):
 * the reign of the royal village the player governs where they stand; a realm founded ahead of
 * them as the charter would; its contentment set by hand; one more of its days taken at once.
 */
public final class GovernanceDebug {

    private static final String PREFIX = "[City Must Grow] ";

    private GovernanceDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Governance governance) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug").then(literal("realm")
                        .then(literal("show").executes(ctx -> show(ctx, governance)))
                        .then(literal("found").executes(ctx -> found(ctx, governance)))
                        .then(literal("contentment").then(argument("value", IntegerArgumentType.integer(0, 100))
                                .executes(ctx -> contentment(ctx, governance, IntegerArgumentType.getInteger(ctx, "value")))))
                        .then(literal("day").executes(ctx -> day(ctx, governance))))));
    }

    private static int show(CommandContext<CommandSourceStack> ctx, Governance governance) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var seat = governance.governed(player);
        var reign = seat.flatMap(found -> Governance.data(player.level()).reign(found.village().id()));
        if (reign.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "you govern no village here"));
            return 0;
        }
        var panel = governance.panel(seat.get(), reign.get());
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + "%s, king %s: contentment %d (%s, %+d a day: %s), tax %s, decree %s, purse %d, soldiers %d/%d, people %d, food %d days"
                .formatted(panel.village(), panel.king(), panel.contentment(), panel.stage(), panel.trend(), panel.factors(), panel.tax(),
                        panel.decree().isEmpty() ? "none" : panel.decree(), panel.purse(), panel.soldiers(), panel.cap(), panel.population(),
                        panel.foodDays())), false);
        return reign.get().contentment();
    }

    private static int found(CommandContext<CommandSourceStack> ctx, Governance governance) throws CommandSyntaxException {
        return governance.found(ctx.getSource().getPlayerOrException()) ? 1 : 0;
    }

    private static int contentment(CommandContext<CommandSourceStack> ctx, Governance governance, int value)
            throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var seat = governance.governed(player);
        var data = Governance.data(player.level());
        var reign = seat.flatMap(found -> data.reign(found.village().id()));
        if (reign.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "you govern no village here"));
            return 0;
        }
        data.put(reign.get().withContentment(value));
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + seat.get().village().name() + " contentment " + value), false);
        return value;
    }

    private static int day(CommandContext<CommandSourceStack> ctx, Governance governance) throws CommandSyntaxException {
        var player = ctx.getSource().getPlayerOrException();
        var seat = governance.governed(player);
        var data = Governance.data(player.level());
        var reign = seat.flatMap(found -> data.reign(found.village().id()));
        if (reign.isEmpty()) {
            ctx.getSource().sendFailure(Component.literal(PREFIX + "you govern no village here"));
            return 0;
        }
        long day = Math.max(reign.get().lastDay() + 1, seat.get().village().day());
        var after = governance.take(seat.get().dimension(), seat.get().village(), reign.get(), day);
        after.ifPresentOrElse(data::put, () -> data.end(seat.get().village().id()));
        seat.get().dimension().villages().save(seat.get().village());
        ctx.getSource().sendSuccess(() -> Component.literal(PREFIX + seat.get().village().name() + " day " + day + ": "
                + after.map(Reign::contentment).map(c -> "contentment " + c).orElse("the king was thrown out")), false);
        return after.map(Reign::contentment).orElse(0);
    }
}
