package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.StorehouseTakes;
import com.devscafe.citymustgrow.core.port.StorehouseWorld;
import com.devscafe.citymustgrow.core.port.StorehouseWorld.InUse;
import com.devscafe.citymustgrow.core.port.StorehouseWorld.Missing;
import com.devscafe.citymustgrow.core.port.StorehouseWorld.Present;
import com.devscafe.citymustgrow.core.port.StorehouseWorld.Unloaded;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Storehouse;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Objects;
import java.util.Optional;

/**
 * Use case: every village keeps a real warehouse chest in sync with its stock.
 *
 * <p>Without a chest, the village builds one next to its center as soon as it has two logs to
 * spare (a vanilla chest costs eight planks). With a chest, takes and gifts are applied to the
 * stock and the chest is refilled; a missing chest takes what it showed with it. Unloaded chests
 * and chests a player has open are left alone.
 */
public final class StorehouseKeeper {

    public static final int CHEST_COST_LOGS = 2;

    private final VillageRepository repository;
    private final StorehouseWorld world;
    private final StorehouseTakes takes;

    public StorehouseKeeper(VillageRepository repository, StorehouseWorld world) {
        this(repository, world, StorehouseTakes.NONE);
    }

    /** @param takes told when goods left the chest while known players had it open */
    public StorehouseKeeper(VillageRepository repository, StorehouseWorld world, StorehouseTakes takes) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.world = Objects.requireNonNull(world, "world");
        this.takes = Objects.requireNonNull(takes, "takes");
    }

    /** Scheduler job: keep every village's warehouse. */
    public void keepAll() {
        repository.all().forEach(this::keep);
    }

    public void keep(Village village) {
        boolean changed = village.storehouse().map(storehouse -> sync(village, storehouse)).orElseGet(() -> build(village));
        if (changed) {
            repository.save(village);
        }
    }

    /**
     * Brings the chest in line with the stock right now, without building one. Returns false
     * while that is impossible (chest unloaded or open): anything that moves stock players can
     * see in the chest (a trade) must then wait, or the chest would show goods the village no
     * longer has.
     */
    public boolean settle(Village village) {
        var storehouse = village.storehouse();
        if (storehouse.isEmpty()) {
            return true;
        }
        boolean settled = switch (world.observe(storehouse.get().chest())) {
            case Unloaded unloaded -> false;
            case InUse inUse -> {
                storehouse.get().openedBy(inUse.users());
                yield false;
            }
            case Missing missing -> sync(village, storehouse.get());
            case Present present -> sync(village, storehouse.get());
        };
        if (settled) {
            repository.save(village);
        }
        return settled;
    }

    private boolean sync(Village village, Storehouse storehouse) {
        return switch (world.observe(storehouse.chest())) {
            case Unloaded unloaded -> false;
            case InUse inUse -> {
                storehouse.openedBy(inUse.users());
                yield false;
            }
            case Missing missing -> {
                village.loseStorehouse();
                yield true;
            }
            case Present chest -> {
                var missing = storehouse.missingFrom(chest.goods());
                var takers = storehouse.takeUsers();
                var display = storehouse.reconcile(village.stockpile(), chest.goods(), chest.slots(), world::stackSize);
                if (!missing.isEmpty() && !takers.isEmpty()) {
                    takes.taken(village, takers, missing);
                }
                world.show(storehouse.chest(), display);
                yield true;
            }
        };
    }

    private boolean build(Village village) {
        var wood = spareLogs(village);
        if (wood.isEmpty()) {
            return false;
        }
        var spot = world.findChestSpot(village.site().center());
        if (spot.isEmpty() || !world.placeChest(spot.get())) {
            return false;
        }
        village.stockpile().withdrawUpTo(wood.get(), CHEST_COST_LOGS);
        sync(village, village.establishStorehouse(spot.get()));
        return true;
    }

    private Optional<ResourceId> spareLogs(Village village) {
        return village.stockpile().snapshot().entrySet().stream()
                .filter(entry -> entry.getValue() >= CHEST_COST_LOGS && world.isLog(entry.getKey()))
                .map(java.util.Map.Entry::getKey)
                .findFirst();
    }
}
