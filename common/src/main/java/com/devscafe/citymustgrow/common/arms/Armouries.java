package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.core.arms.Arms;
import com.devscafe.citymustgrow.core.arms.Drilling;
import com.devscafe.citymustgrow.core.arms.Hands;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.devscafe.citymustgrow.core.arms.Stance;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * What the rest of the mod asks of the weapon proficiencies (decision armas-e-maos): a player's
 * proficiencies, practice with a weapon, and the stance their hands make. With the {@code arms}
 * system off nobody learns anything and nothing acts.
 */
public final class Armouries {

    private static volatile Predicate<ServerLevel> enabled = level -> true;

    private Armouries() {
    }

    /** Set once by the composition root: whether the system runs in a level (the {@code arms} switch). */
    public static void enabledBy(Predicate<ServerLevel> switchedOn) {
        enabled = switchedOn;
    }

    public static boolean on(ServerLevel level) {
        return enabled.test(level);
    }

    public static ArmsSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(ArmsSavedData.TYPE);
    }

    public static Arms of(ServerLevel level, UUID player) {
        return data(level).arms(player);
    }

    /** {@code player} did {@code units} of {@code drilling} with a weapon of {@code proficiency}: a level reached is told on the action bar. */
    public static void practise(ServerPlayer player, Proficiency proficiency, Drilling drilling, long units) {
        var level = player.level();
        if (units <= 0 || !on(level)) {
            return;
        }
        var data = data(level);
        var practised = data.arms(player.getUUID()).practise(proficiency, drilling, units);
        data.put(player.getUUID(), practised.arms());
        practised.raised().forEach(raised -> player.displayClientMessage(Component.translatable("citymustgrow.arms.raised",
                Component.translatable("citymustgrow.arms.proficiency." + raised.key()), practised.arms().level(raised)), true));
    }

    /** The stance {@code player}'s hands make now. */
    public static Stance stance(Player player) {
        return Hands.stance(WeaponTags.hold(player.getMainHandItem()), WeaponTags.hold(player.getOffhandItem()));
    }
}
