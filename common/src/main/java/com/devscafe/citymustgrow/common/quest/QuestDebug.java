package com.devscafe.citymustgrow.common.quest;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.quest.Errands;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /citymustgrow debug quest leads|errand <kind>} (decision missoes §11): what the world round
 * the nearest village holds that errands are born of, and what each kind would offer there; the
 * player takes that village's errand of {@code kind} at once, whether or not its board picked it.
 */
public final class QuestDebug {

    private static final String PREFIX = "[City Must Grow] ";

    private QuestDebug() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, Quests quests) {
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug").then(literal("quest")
                        .then(literal("leads").executes(ctx -> leads(ctx, quests)))
                        .then(literal("errand").then(argument("kind", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(Errands.ALL.stream()
                                        .map(errand -> errand.id()), builder))
                                .executes(ctx -> errand(ctx, quests, StringArgumentType.getString(ctx, "kind"))))))));
    }

    private static int leads(CommandContext<CommandSourceStack> ctx, Quests quests) {
        var source = ctx.getSource();
        var village = nearest(source.getLevel(), source.getPosition());
        if (village.isEmpty()) {
            source.sendFailure(Component.literal(PREFIX + "no village"));
            return 0;
        }
        var leads = QuestLeads.of(source.getLevel(), village.get());
        source.sendSuccess(() -> Component.literal(PREFIX + village.get().name() + ": " + leads), false);
        for (var errand : Errands.ALL) {
            var offers = quests.offers(source.getLevel(), village.get(), errand.id());
            source.sendSuccess(() -> Component.literal(PREFIX + errand.id() + " -> " + offers.stream().map(offer -> offer.origin()).toList()),
                    false);
        }
        return leads.size();
    }

    private static int errand(CommandContext<CommandSourceStack> ctx, Quests quests, String kind) throws CommandSyntaxException {
        var source = ctx.getSource();
        var player = source.getPlayerOrException();
        var level = source.getLevel();
        var village = nearest(level, source.getPosition());
        var offer = village.flatMap(found -> quests.offers(level, found, kind).stream().findFirst());
        if (offer.isEmpty()) {
            source.sendFailure(Component.literal(PREFIX + "no " + kind + " errand in the nearest village"));
            return 0;
        }
        boolean taken = quests.take(player, level, village.get(), offer.get());
        source.sendSuccess(() -> Component.literal(PREFIX + (taken ? "took " : "could not take ") + offer.get().origin() + " in "
                + village.get().name()), false);
        return taken ? 1 : 0;
    }

    private static Optional<Village> nearest(ServerLevel level, Vec3 from) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .min(Comparator.comparingDouble((Village found) -> Math.hypot(found.site().center().x() - from.x,
                        found.site().center().z() - from.z)));
    }
}
