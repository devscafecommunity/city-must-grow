package com.devscafe.citymustgrow.common.arms;

import com.devscafe.citymustgrow.core.arms.Arms;
import com.devscafe.citymustgrow.core.arms.ArmsEffect;
import com.devscafe.citymustgrow.core.arms.Drill;
import com.devscafe.citymustgrow.core.arms.Hold;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.devscafe.citymustgrow.core.arms.Stance;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.protocol.ArmsView;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The proficiencies as the identity tag's «Armas» tab shows them (decision armas-e-maos §7). */
public final class ArmsViews {

    private ArmsViews() {
    }

    /** {@code player}'s view: their proficiencies and their hands now. */
    public static ArmsView of(boolean enabled, Arms arms, Player player) {
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        return of(enabled, arms, item(main), WeaponTags.hold(main), item(off), WeaponTags.hold(off), Armouries.stance(player));
    }

    static ArmsView of(boolean enabled, Arms arms, String mainItem, Hold main, String offItem, Hold off, Stance stance) {
        var lines = Arrays.stream(Proficiency.values()).map(proficiency -> line(arms, proficiency)).toList();
        return new ArmsView(enabled, lines, new ArmsView.Hands(mainItem, key(main), offItem, key(off), stance.offHandStrike(),
                stance.encumbered(), stance.shieldBlocks()));
    }

    private static ArmsView.Line line(Arms arms, Proficiency proficiency) {
        var progress = arms.progress(proficiency);
        int level = progress.level();
        var next = level >= XpCurve.MAX_LEVEL ? List.<ArmsView.Bonus>of() : bonuses(proficiency, level + 1);
        return new ArmsView.Line(proficiency.key(), level, arms.xp(proficiency), progress.into(), progress.span(),
                bonuses(proficiency, level), next);
    }

    private static List<ArmsView.Bonus> bonuses(Proficiency proficiency, int level) {
        return Drill.gains(proficiency).stream().map(gain -> new ArmsView.Bonus(gain.effect().key(), unit(gain.effect()),
                gain.at(level))).toList();
    }

    private static ArmsView.Unit unit(ArmsEffect effect) {
        return ArmsView.Unit.valueOf(effect.unit().name().toUpperCase(Locale.ROOT));
    }

    private static String key(Hold hold) {
        return hold.proficiency().map(Proficiency::key).orElse("");
    }

    private static String item(ItemStack stack) {
        return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
