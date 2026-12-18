package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.MarketService;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.trade.TraderId;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.phys.AABB;

/**
 * What a village holds against players who hurt its own (R4.9): a blow from a player to one of its
 * villagers or iron golems costs standing, killing one costs much more ({@link MarketService#harm}).
 * Read from what vanilla already remembers (who last hurt the creature, and when; who gets the
 * credit for its death), so it works the same on every loader without events. Vanilla's gossip
 * (villagers' own discounts) is left as it is: the village's standing is the one source of truth for
 * the mod's market, contracts and caravans.
 */
public final class LevelGrievances {

    /** Villages look at their people this often. */
    public static final long STEP_TICKS = 10;
    /** A creature this far from a village's center is one of its own. */
    static final int RADIUS = 48;
    /** A blow older than this (ticks) when first seen is not counted: it happened before we looked. */
    private static final int FRESH_TICKS = 40;

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Supplier<MarketService> market;
    /** Told of every blow and death counted, besides the market (the village's people remember: conversas-e-relacoes). */
    private Harm heard = (village, player, creature, killed) -> { };
    /** The time of the last blow counted on each creature. */
    private final Map<UUID, Integer> counted = new HashMap<>();
    /** Creatures whose death was already counted. */
    private final Set<UUID> mourned = new HashSet<>();

    public LevelGrievances(ServerLevel level, VillageRepository villages, Supplier<MarketService> market) {
        this.level = level;
        this.villages = villages;
        this.market = market;
    }

    /** What else hears of a blow or a death a player dealt one of a village's own. */
    @FunctionalInterface
    public interface Harm {
        void harmed(Village village, ServerPlayer player, LivingEntity creature, boolean killed);
    }

    /** These grievances, also telling {@code harm} of what they count. */
    public LevelGrievances heard(Harm harm) {
        this.heard = java.util.Objects.requireNonNull(harm, "harm");
        return this;
    }

    public void step() {
        // Each creature belongs to the nearest village whose reach it is in, never just the first one listed.
        var nearest = new java.util.LinkedHashMap<UUID, Village>();
        var distance = new HashMap<UUID, Double>();
        var creatures = new java.util.LinkedHashMap<UUID, LivingEntity>();
        for (var village : villages.all()) {
            var center = village.site().center();
            if (!level.hasChunk(center.x() >> 4, center.z() >> 4)) {
                continue;
            }
            var area = new AABB(center.x() - RADIUS, center.y() - RADIUS, center.z() - RADIUS,
                    center.x() + RADIUS, center.y() + RADIUS, center.z() + RADIUS);
            for (var creature : level.getEntitiesOfClass(LivingEntity.class, area, LevelGrievances::ofTheVillage)) {
                var id = creature.getUUID();
                double away = creature.distanceToSqr(center.x() + 0.5, center.y(), center.z() + 0.5);
                if (away < distance.getOrDefault(id, Double.MAX_VALUE)) {
                    distance.put(id, away);
                    nearest.put(id, village);
                    creatures.put(id, creature);
                }
            }
        }
        nearest.forEach((id, village) -> look(village, creatures.get(id)));
        Set<UUID> seen = new HashSet<>(nearest.keySet());
        counted.keySet().retainAll(seen);
        mourned.retainAll(seen);
    }

    private static boolean ofTheVillage(LivingEntity creature) {
        return Townsfolk.is(creature) || creature instanceof IronGolem golem && !golem.isPlayerCreated();
    }

    private void look(Village village, LivingEntity creature) {
        var id = creature.getUUID();
        if (creature.isDeadOrDying()) {
            if (mourned.add(id) && creature.getKillCredit() instanceof ServerPlayer player) {
                blame(village, player, creature, true);
            }
            return;
        }
        int when = creature.getLastHurtByMobTimestamp();
        if (creature.getLastHurtByPlayer() instanceof ServerPlayer player && creature.getLastHurtByMob() == player
                && when > counted.getOrDefault(id, Integer.MIN_VALUE)
                && creature.tickCount - when <= FRESH_TICKS) {
            counted.put(id, when);
            blame(village, player, creature, false);
        }
    }

    private void blame(Village village, ServerPlayer player, LivingEntity creature, boolean killed) {
        var kind = BuiltInRegistries.ENTITY_TYPE.getKey(creature.getType());
        long lost = market.get().harm(village, new TraderId(player.getUUID()), ResourceId.of(kind.getNamespace(), kind.getPath()),
                killed);
        player.displayClientMessage(Component.translatable(killed ? "citymustgrow.news.killed" : "citymustgrow.news.harmed",
                village.name(), lost).withStyle(ChatFormatting.RED), true);
        heard.harmed(village, player, creature, killed);
    }
}
