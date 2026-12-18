package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.craft.LevelCrafting;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.TreeMap;
import java.util.function.ToIntFunction;
import net.minecraft.server.level.ServerLevel;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.phys.AABB;

/**
 * The best level of each profession among the village's living, employed villagers around its
 * center (R1.23): what a contract may grow to. Only villagers in loaded chunks count, as for the
 * crafting chains; a profession nobody has is 0.
 */
public final class Craftsmen {

    private Craftsmen() {
    }

    public static ToIntFunction<ResourceId> of(ServerLevel level, Village village) {
        var center = village.site().center();
        int radius = LevelCrafting.RADIUS;
        var area = new AABB(center.x() - radius, center.y() - radius, center.z() - radius,
                center.x() + radius, center.y() + radius, center.z() + radius);
        var best = new TreeMap<ResourceId, Integer>();
        for (var villager : Townsfolk.around(level, area, Actor::isAlive)) {
            var data = villager.getVillagerData();
            data.profession().unwrapKey().ifPresent(key -> {
                var profession = ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath());
                best.merge(profession, data.level(), Math::max);
            });
        }
        return profession -> best.getOrDefault(profession, 0);
    }
}
