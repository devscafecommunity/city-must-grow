package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.trade.Goods;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.FastGrowth;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.StreamSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;

/**
 * Debug fast growth ({@code /citymustgrow debug fastgrowth}): every village near a player gets
 * what it needs in its stock as soon as it needs it ({@link FastGrowth}),
 * and starts its next building as soon as the last one is done, without waiting for its daily
 * council. Only the village's own builder works at night: vanilla villagers keep their hours (RP.9).
 *
 * <p>Off by default and never saved: a debug switch for the running server. It runs on game
 * ticks, so ultra tick speeds it up with the rest of the world.
 */
public final class LevelFastGrowth {

    /** Stocks are topped up and idle villages decide once a second. */
    public static final long STEP_TICKS = 20;
    /** A village that could not start anything (no room, not calm) tries again ten seconds later. */
    static final long RETRY_TICKS = 200;

    private final ServerLevel level;
    private final VillageRepository villages;
    private final LevelGrowth growth;
    private final Supplier<WorldContent> content;
    private final Personas personas;
    /** When each village that started nothing may decide again. */
    private final Map<VillageId, Long> retryAt = new HashMap<>();
    private boolean on;
    private long supplied;
    private long started;

    public LevelFastGrowth(ServerLevel level, VillageRepository villages, LevelGrowth growth,
                           Supplier<WorldContent> content, Personas personas) {
        this.level = level;
        this.villages = villages;
        this.growth = growth;
        this.content = content;
        this.personas = personas;
    }

    public void on(boolean on) {
        this.on = on;
        retryAt.clear();
        supplied = 0;
        started = 0;
    }

    public boolean on() {
        return on;
    }

    /** Goods put in stocks since fast growth was turned on. */
    public long supplied() {
        return supplied;
    }

    /** Buildings started by fast growth since it was turned on. */
    public long started() {
        return started;
    }

    /** Scheduler job: every active village is supplied and, if idle, starts its next building. */
    public void step() {
        if (!on) {
            return;
        }
        var kit = kit();
        villages.all().stream().filter(this::isActive).forEach(village -> grow(village, kit));
    }

    /** Supplies one village now and, if idle, has it start its next building (whether fast growth is on or not). */
    public void grow(Village village) {
        grow(village, kit());
    }

    private void grow(Village village, Set<ResourceId> kit) {
        boolean changed = supply(village, FastGrowth.floors(kit, singles(kit), wanted(village)));
        long now = level.getGameTime();
        if (village.construction().isEmpty() && retryAt.getOrDefault(village.id(), Long.MIN_VALUE) <= now) {
            var attempts = growth.decide(village);
            if (!startedAny(attempts) && attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.CANNOT_AFFORD)) {
                // It just told what it lacks: the bill shows up in its stock, and it tries again.
                changed |= supply(village, FastGrowth.floors(List.of(), wanted(village)));
                attempts = growth.decide(village);
            }
            if (startedAny(attempts)) {
                started++;
                retryAt.remove(village.id());
            } else {
                retryAt.put(village.id(), now + RETRY_TICKS);
            }
        }
        if (changed) {
            villages.save(village);
        }
    }

    private boolean supply(Village village, Map<ResourceId, Long> floors) {
        var added = FastGrowth.topUp(village.stockpile(), floors);
        supplied += added.values().stream().mapToLong(Long::longValue).sum();
        return !added.isEmpty();
    }

    private static boolean startedAny(List<VillageGrowth.Attempt> attempts) {
        return attempts.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED);
    }

    /**
     * Everything the village pays with besides its buildings: the works kit, its founding stock,
     * what the cleric heals with, what guards are hired with and the kit each guard wears.
     */
    private Set<ResourceId> kit() {
        var loaded = content.get();
        var kit = new LinkedHashSet<>(FastGrowth.WORKS_KIT);
        kit.addAll(loaded.founding().keySet());
        loaded.defense().healing().cost().forEach(cost -> kit.add(cost.item()));
        loaded.recruitment().prices().forEach(price -> kit.add(price.item()));
        loaded.recruitment().archetypes().stream()
                .flatMap(id -> personas.get(id).stream())
                .map(Persona::equipment)
                .forEach(equipment -> equipment.values().forEach(item -> kit.add(Goods.id(item))));
        return kit;
    }

    /** The goods of the kit that do not stack: a few of each are enough. */
    private static Set<ResourceId> singles(Set<ResourceId> kit) {
        var singles = new LinkedHashSet<ResourceId>();
        kit.forEach(good -> Optional.ofNullable(Identifier.tryBuild(good.namespace(), good.path()))
                .flatMap(BuiltInRegistries.ITEM::getOptional)
                .filter(item -> item.getDefaultMaxStackSize() == 1)
                .ifPresent(item -> singles.add(good)));
        return singles;
    }

    /** The bill of the building the village last could not afford, a tag paid with its first item. */
    private Map<ResourceId, Long> wanted(Village village) {
        var wanted = new TreeMap<ResourceId, Long>();
        growth.materialsWanted(village.id()).forEach((key, amount) -> itemFor(key)
                .ifPresent(item -> wanted.merge(item, amount, Long::sum)));
        return wanted;
    }

    private static Optional<ResourceId> itemFor(MaterialKey key) {
        return switch (key) {
            case MaterialKey.Item item -> Optional.of(item.id());
            case MaterialKey.Tag tag -> Optional.ofNullable(Identifier.tryBuild(tag.id().namespace(), tag.id().path()))
                    .flatMap(id -> StreamSupport.stream(BuiltInRegistries.ITEM
                            .getTagOrEmpty(TagKey.create(Registries.ITEM, id)).spliterator(), false).findFirst())
                    .map(holder -> Goods.id(holder.value()));
        };
    }

    private boolean isActive(Village village) {
        var center = village.site().center();
        return level.isPositionEntityTicking(new BlockPos(center.x(), center.y(), center.z()));
    }
}
