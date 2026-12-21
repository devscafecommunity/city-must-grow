package com.devscafe.citymustgrow.common.craft;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.craft.Chain;
import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.phys.AABB;

/**
 * Tells the abstract crafting what only the world knows (R1.33, R1.34): the level of the best
 * villager of a job around the village's center, and what the village keeps back for its own
 * buildings. Jobs that are no villager profession (the mod's woodcutter and miner; its own trades,
 * as the baker, are professions) have no real villager to look at and count as level 1, like any abstract worker. Its craftsmen at work in the
 * village's workshops are seen too ({@link WorkshopLife}): only they make a workshop's goods.
 */
public final class LevelCrafting {

    /** Blocks around the center a village's craftsmen may be. */
    public static final int RADIUS = 64;

    private final ServerLevel level;
    private final Supplier<Crafts> crafts;
    private final CraftingContext context;
    private final BiFunction<Village, ResourceId, Long> works;
    private final WorkshopLife workshops;

    /** @param works units of a material the village's next building still lacks, which crafting leaves alone */
    public LevelCrafting(ServerLevel level, Supplier<Crafts> crafts, CraftingContext context,
                         BiFunction<Village, ResourceId, Long> works) {
        this.level = level;
        this.crafts = crafts;
        this.context = context;
        this.works = works;
        this.workshops = new WorkshopLife(level);
    }

    public void observe(Village village) {
        var craftsmen = workshops.step(village);
        // What the forge's chain made unseen becomes weapons of the village's armoury (decision forja-e-armas §5).
        com.devscafe.citymustgrow.common.smith.SmithWork.takeIn(level, village);
        for (var chain : crafts.get().chains()) {
            context.observeLevel(village.id(), chain.job(), levelOf(village, chain));
            if (chain.workshop().isPresent()) {
                context.observeCraftsmen(village.id(), chain.job(), craftsmen.getOrDefault(chain.job(), 0));
            }
            chain.inputs().keySet().forEach(good -> context.reserve(village.id(), good, works.apply(village, good)));
        }
    }

    /** The best level among the real villagers of the chain's profession (vanilla's or the mod's) near the center; 1 if none is loaded. */
    private int levelOf(Village village, Chain chain) {
        var center = village.site().center();
        boolean profession = net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION.containsKey(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(chain.job().namespace(), chain.job().path()));
        if (!profession || !level.hasChunk(center.x() >> 4, center.z() >> 4)) {
            return CraftingContext.UNSEEN_LEVEL;
        }
        var area = new AABB(center.x() - RADIUS, center.y() - RADIUS, center.z() - RADIUS,
                center.x() + RADIUS, center.y() + RADIUS, center.z() + RADIUS);
        return Math.max(CraftingContext.UNSEEN_LEVEL, Townsfolk.around(level, area,
                        villager -> villager.getVillagerData().profession().unwrapKey()
                                .map(key -> key.identifier().toString().equals(chain.job().toString())).orElse(false))
                .stream().mapToInt(villager -> villager.getVillagerData().level()).max().orElse(0));
    }
}
