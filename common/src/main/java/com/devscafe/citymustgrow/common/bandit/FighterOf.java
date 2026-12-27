package com.devscafe.citymustgrow.common.bandit;

import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.core.power.Fighter;
import com.devscafe.citymustgrow.core.power.Strength;
import java.util.ArrayList;
import java.util.Collection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Anyone in the world as the power comparison sees them (decision bandidos-e-desvantagem §2.1):
 * their health now, their armour points and the blow of what they hold (a bow or crossbow counts
 * {@link #SHOT}). A player's main level on their sheet is their skill: 2 % a level, up to half again.
 */
public final class FighterOf {

    /** What an arrow takes, about: a bow or crossbow counts this blow. */
    static final double SHOT = 6;
    static final double SKILL_PER_LEVEL = 0.02;
    static final double MOST_SKILL = 1.5;

    private FighterOf() {
    }

    /** {@code body} as a fighter, with no skill beyond its kit. */
    public static Fighter of(LivingEntity body) {
        return of(body, 1);
    }

    /** A player as a fighter: their sheet's main level is their skill. */
    public static Fighter of(ServerPlayer player) {
        var level = player.level();
        int main = Sheets.on(level) ? Sheets.of(level, player.getUUID()).mainLevel() : 0;
        return of(player, Math.min(MOST_SKILL, 1 + SKILL_PER_LEVEL * main));
    }

    static Fighter of(LivingEntity body, double skill) {
        double attack = ranged(body.getMainHandItem()) || ranged(body.getOffhandItem()) ? SHOT
                : body.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? body.getAttributeValue(Attributes.ATTACK_DAMAGE) : 1;
        return new Fighter(Math.max(0, body.getHealth()), Math.max(0, body.getArmorValue()), Math.max(0, attack), skill);
    }

    private static boolean ranged(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.world.item.BowItem || stack.is(Items.CROSSBOW);
    }

    /** The strength of {@code bodies} together, players by their sheet. */
    public static Strength strength(Collection<? extends LivingEntity> bodies) {
        var fighters = new ArrayList<Fighter>();
        for (var body : bodies) {
            if (body.isAlive()) {
                fighters.add(body instanceof ServerPlayer player ? of(player) : of(body));
            }
        }
        return Strength.of(fighters);
    }
}
