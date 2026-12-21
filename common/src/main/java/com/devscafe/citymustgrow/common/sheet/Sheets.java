package com.devscafe.citymustgrow.common.sheet;

import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.reading.Learned;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * What the rest of the mod asks of the players' sheets (decision ficha-do-jogador): grant the
 * experience of something a player did, and look up what an effect is worth for a player, for a
 * village's commander, or for whoever supervises a builder. The rules are the core's ({@link Sheet},
 * {@link PerkTree}); the sheets are kept with the overworld. With the {@code progression} system off
 * nobody learns anything and every effect is worth nothing.
 */
public final class Sheets {

    /** A player this close to a builder supervises its work. */
    public static final double SUPERVISE_RADIUS = 16;
    private static final double PERCENT = 100.0;

    private static volatile Predicate<ServerLevel> enabled = level -> true;
    /** The perks a player holds beside their sheet's (unlocked by books: decision livros §5). */
    private static volatile BiFunction<ServerLevel, UUID, List<String>> learned = (level, player) -> List.of();

    private Sheets() {
    }

    /** Set once by the composition root: whether the system runs in a level (the {@code progression} switch). */
    public static void enabledBy(Predicate<ServerLevel> switchedOn) {
        enabled = switchedOn;
    }

    /** Set once by the composition root: the perks each player holds beside their sheet's (the books'). */
    public static void learnedFrom(BiFunction<ServerLevel, UUID, List<String>> perks) {
        learned = perks;
    }

    public static boolean on(ServerLevel level) {
        return enabled.test(level);
    }

    /** The world's sheets. */
    public static SheetSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(SheetSavedData.TYPE);
    }

    public static Sheet of(ServerLevel level, UUID player) {
        return data(level).sheet(player);
    }

    /** {@code player} did {@code units} of {@code practice}: its skill learns, and a level reached is told on the action bar. */
    public static void practise(ServerPlayer player, Practice practice, long units) {
        var level = player.level();
        if (units <= 0 || !on(level)) {
            return;
        }
        var data = data(level);
        var practised = Learned.practise(data.sheet(player.getUUID()), learned.apply(level, player.getUUID()), PerkTree.DEFAULT,
                practice, units);
        data.put(player.getUUID(), practised.sheet());
        practised.raised().forEach(skill -> player.displayClientMessage(Component.translatable("citymustgrow.sheet.raised",
                Component.translatable("citymustgrow.sheet.skill." + skill.key()), practised.sheet().level(skill)), true));
    }

    /** What {@code effect} is worth for {@code player}: the sum over their perks, in the effect's unit; 0 with the system off. */
    public static int modifier(ServerLevel level, UUID player, Effect effect) {
        return on(level) ? Learned.withPerks(of(level, player), learned.apply(level, player)).modifier(PerkTree.DEFAULT, effect) : 0;
    }

    /** The extra relation an eloquent player wins on top of {@code gained} (rounded up); 0 for a loss. */
    public static int relationBonus(ServerLevel level, UUID player, int gained) {
        return gained <= 0 ? 0 : (int) Math.ceil(gained * modifier(level, player, Effect.RELATION_GAIN) / PERCENT);
    }

    /** {@code player} used {@code village}'s strategist's table: they command it now. */
    public static void command(ServerPlayer player, VillageId village) {
        if (on(player.level())) {
            data(player.level()).command(village, player.getUUID());
        }
    }

    /** The guards {@code village}'s commander adds to its cap; 0 without one. */
    public static int leadership(ServerLevel level, VillageId village) {
        return data(level).commander(village).map(player -> modifier(level, player, Effect.GUARD_CAP)).orElse(0);
    }

    /**
     * A builder at {@code at} takes a step: every player close enough supervises it (and learns
     * engineering by it); the work goes faster by the best supervisor's bonus, which is returned (percent).
     */
    public static int supervise(ServerLevel level, Vec3 at) {
        if (!on(level)) {
            return 0;
        }
        int best = 0;
        for (var player : level.players()) {
            if (!player.isSpectator() && player.position().closerThan(at, SUPERVISE_RADIUS)) {
                practise(player, Practice.SUPERVISED_STEP, 1);
                best = Math.max(best, modifier(level, player.getUUID(), Effect.WORK_SPEED));
            }
        }
        return best;
    }

    /** {@code player} asks for perk {@code id}: taken if the rules allow it. */
    public static Sheet.Taking take(ServerPlayer player, String id) {
        var data = data(player.level());
        var taking = data.sheet(player.getUUID()).take(PerkTree.DEFAULT, id);
        if (taking.verdict() == Sheet.Verdict.OK) {
            data.put(player.getUUID(), taking.sheet());
        }
        return taking;
    }
}
