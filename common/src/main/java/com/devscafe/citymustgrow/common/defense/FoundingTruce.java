package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.phys.AABB;

/**
 * A village's first days are a truce (decision geracao-de-vilas §10, {@link Boom#inTruce}): the
 * monsters the night brings onto its land are driven off before they reach its people, so a
 * village is not undone by its first night, before it has guards, walls or light.
 *
 * <p>Only what the world spawned of itself goes: a monster someone keeps (named, a test's, one a
 * spawner keeps) and the raiders of a raid, which a player brings on, are left to the village's
 * defence like any other day.
 */
public final class FoundingTruce {

    /** How often the land of a village under truce is looked over: once a second. */
    public static final long STEP_TICKS = 20;
    /** How far above and below its center the village's land is looked over. */
    static final int HEIGHT = 32;

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Function<Village, Land> lands;
    private final Supplier<Boom> rules;

    public FoundingTruce(ServerLevel level, VillageRepository villages, Function<Village, Land> lands, Supplier<Boom> rules) {
        this.level = level;
        this.villages = villages;
        this.lands = lands;
        this.rules = rules;
    }

    /** Scheduler job: every village under truce, where the world ticks, is rid of the monsters on its land. How many went. */
    public int step() {
        long today = GameTime.day(level.getGameTime());
        int driven = 0;
        for (var village : villages.all()) {
            var center = village.site().center();
            if (rules.get().inTruce(village.life().fortune().founded(), today)
                    && level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()))) {
                driven += driveOff(village);
            }
        }
        return driven;
    }

    /** The monsters the world spawned on the village's land go, in a puff of smoke. How many went. */
    int driveOff(Village village) {
        var land = lands.apply(village);
        var center = village.site().center();
        var box = new AABB(center.x() - land.radius(), center.y() - HEIGHT, center.z() - land.radius(),
                center.x() + land.radius() + 1, center.y() + HEIGHT, center.z() + land.radius() + 1);
        var monsters = level.getEntitiesOfClass(Mob.class, box, mob -> mob.isAlive() && mob instanceof Enemy
                && !mob.isPersistenceRequired() && !(mob instanceof Raider raider && raider.hasActiveRaid())
                && land.contains(mob.getBlockX(), mob.getBlockZ()));
        for (var monster : monsters) {
            level.sendParticles(ParticleTypes.POOF, monster.getX(), monster.getY() + monster.getBbHeight() / 2,
                    monster.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
            monster.discard();
        }
        return monsters.size();
    }
}
