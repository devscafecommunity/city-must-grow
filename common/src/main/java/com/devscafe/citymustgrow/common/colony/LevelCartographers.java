package com.devscafe.citymustgrow.common.colony;

import com.devscafe.citymustgrow.core.village.Village;
import net.minecraft.server.level.ServerLevel;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.phys.AABB;

/**
 * The level of a village's cartographer, read from the vanilla villagers around its center (R2.24).
 * A cartographer in unloaded land is not seen, so the village counts as having none until its
 * chunks load: colonization waits, it does not guess.
 */
public final class LevelCartographers {

    /** Blocks around the center a village's cartographer may be. */
    public static final int RADIUS = 64;

    private final ServerLevel level;

    public LevelCartographers(ServerLevel level) {
        this.level = level;
    }

    /** Highest level among the cartographers near the village's center; 0 if none is loaded. */
    public int levelOf(Village village) {
        return levelOf(village, VillagerProfession.CARTOGRAPHER);
    }

    /** Highest level among the village's librarians (RP.5: the one who decides what it builds); 0 if none. */
    public int librarianLevelOf(Village village) {
        return levelOf(village, VillagerProfession.LIBRARIAN);
    }

    private int levelOf(Village village, net.minecraft.resources.ResourceKey<VillagerProfession> profession) {
        var center = village.site().center();
        if (!level.hasChunk(center.x() >> 4, center.z() >> 4)) {
            return 0;
        }
        var area = new AABB(center.x() - RADIUS, center.y() - RADIUS, center.z() - RADIUS,
                center.x() + RADIUS, center.y() + RADIUS, center.z() + RADIUS);
        return Townsfolk.around(level, area,
                        villager -> villager.getVillagerData().profession().is(profession))
                .stream().mapToInt(villager -> villager.getVillagerData().level()).max().orElse(0);
    }
}
