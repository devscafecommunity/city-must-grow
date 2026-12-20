package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Friendly fire (playtest 2026-12-20: «mercenários quando atiram em si próprios ficam a agredir uns
 * aos outros e brigam entre si»): a real arrow loosed by one of the realm's archers into a comrade
 * (another of the same retinue, a guard of the same village, a guard of another, the player who leads
 * them) hurts no one and starts no brawl.
 */
final class FriendlyFireGameTests {

    private static final ResourceId ARCHER = ResourceId.parse("citymustgrow:troop/plains/archer");

    private FriendlyFireGameTests() {
    }

    /** A real arrow of {@code shooter}'s, a step and a half west of {@code victim}, flying straight at them. */
    private static void loose(GameTestHelper helper, Actor shooter, LivingEntity victim) {
        var arrow = ProjectileUtil.getMobArrow(shooter, new ItemStack(Items.ARROW), 1, new ItemStack(Items.BOW));
        arrow.setPos(victim.getX() - 1.5, victim.getY() + victim.getBbHeight() * 0.5, victim.getZ());
        arrow.shoot(1, 0, 0, 2.0f, 0);
        helper.getLevel().addFreshEntity(arrow);
    }

    private static Actor archer(GameTestHelper helper, int x, int z) {
        var persona = CityMustGrow.running().orElseThrow().personas().get(ARCHER).orElseThrow();
        var actor = Actor.spawn(helper.getLevel(), persona, helper.absolutePos(new BlockPos(x, 1, z)));
        actor.getNavigation().stop();
        return actor;
    }

    private static Actor guard(GameTestHelper helper, VillageId village, int x, int z) {
        var actor = archer(helper, x, z);
        var persona = CityMustGrow.running().orElseThrow().personas().get(ARCHER).orElseThrow();
        actor.serve(village, "Vale", persona);
        return actor;
    }

    private static String state(LivingEntity who) {
        return who.getName().getString() + " " + who.getHealth() + "/" + who.getMaxHealth() + " target "
                + (who instanceof Actor actor && actor.getTarget() != null ? actor.getTarget().getName().getString() : "none");
    }

    /** Hit, nobody bleeds and no one takes a comrade as a target. */
    private static void unharmedAndAtPeace(GameTestHelper helper, List<? extends LivingEntity> comrades) {
        for (var who : comrades) {
            helper.assertTrue(who.getHealth() == who.getMaxHealth(), "a comrade's arrow hurts no one: " + state(who));
            if (who instanceof Actor actor) {
                helper.assertTrue(actor.getTarget() == null || !comrades.contains(actor.getTarget()),
                        "and turns no one on a comrade: " + state(who));
            }
        }
    }

    /**
     * Two archers of one player's retinue: one's arrow flies into the other, and his into the
     * first, and the leader takes one too. No one bleeds and they keep the peace.
     */
    static void retinueArchersHitByTheirComradesArrowsNeitherBleedNorBrawl(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var player = GameTestSupport.connectPlayer(helper, "friendly-fire");
        var at = helper.absolutePos(new BlockPos(12, 1, 12));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        Taverns.data(level).put(player.getUUID(), Retinue.NONE.hire(ARCHER, 2, 1, Taverns.today(level)));
        mod.taverns().follow(player);
        var bodies = mod.taverns().bodies().of(player.getUUID());
        helper.assertTrue(bodies.size() == 2, "two archers follow: " + bodies.size());
        var first = bodies.get(0);
        var second = bodies.get(1);
        helper.startSequence()
                .thenExecute(() -> {
                    loose(helper, first, second);
                    loose(helper, second, first);
                    loose(helper, first, player);
                })
                .thenIdle(30)
                .thenExecute(() -> unharmedAndAtPeace(helper, List.of(first, second, player)))
                .thenExecute(() -> {
                    // Whatever the blow (one that landed before the fix, a sweep), a comrade is never taken as a target.
                    second.setLastHurtByMob(first);
                    first.setLastHurtByMob(second);
                })
                .thenIdle(10)
                .thenExecute(() -> helper.assertTrue(first.getTarget() != second && second.getTarget() != first,
                        "hurt by a comrade, no one turns on them: " + state(first) + "; " + state(second)))
                .thenExecute(() -> leave(helper, player))
                .thenSucceed();
    }

    /**
     * The same flaw in a village's guards (a sibling path): one guard's arrow into another of the
     * same village, and into a guard of another village; and a retinue's arrow into a guard.
     */
    static void guardsHitByOtherGuardsArrowsNeitherBleedNorBrawl(GameTestHelper helper) {
        var vale = new VillageId(UUID.randomUUID());
        var monte = new VillageId(UUID.randomUUID());
        var a = guard(helper, vale, 6, 6);
        var b = guard(helper, vale, 10, 6);
        var c = guard(helper, monte, 14, 6);
        helper.startSequence()
                .thenExecute(() -> {
                    loose(helper, a, b);
                    loose(helper, b, c);
                    loose(helper, c, a);
                })
                .thenIdle(30)
                .thenExecute(() -> unharmedAndAtPeace(helper, List.of(a, b, c)))
                .thenExecute(() -> {
                    // The realm's arms still bite what is no one's: a stray zombie takes the arrow.
                    var zombie = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(6, 1, 14));
                    loose(helper, a, zombie);
                })
                .thenIdle(10)
                .thenExecute(() -> {
                    var zombies = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class,
                            new net.minecraft.world.phys.AABB(helper.absolutePos(BlockPos.ZERO)).inflate(30));
                    helper.assertTrue(zombies.stream().anyMatch(z -> z.getHealth() < z.getMaxHealth()),
                            Component.literal("an outsider is still hurt by a guard's arrow").getString());
                    zombies.forEach(net.minecraft.world.entity.Entity::discard);
                    List.of(a, b, c).forEach(Actor::discard);
                })
                .thenSucceed();
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        var mod = CityMustGrow.running().orElseThrow();
        Taverns.data(helper.getLevel()).put(player.getUUID(), Retinue.NONE);
        mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
        helper.getLevel().getServer().getPlayerList().remove(player);
    }
}
