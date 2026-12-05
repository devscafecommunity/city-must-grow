package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A request a player placed with a villager: paid for, and waiting to be made ({@code readyAt})
 * and then collected. It stores how the item is made, not the item: the enchantments are rolled
 * from {@code seed} when it is collected, within {@code levels} (already rolled and recorded, so
 * what the screen promised is what comes out), so the file holds no registry data.
 *
 * @param rare      the rare enchantment added on top, with {@code rareLevel}
 */
public record Request(long id, UUID villager, UUID player, ResourceId item, int grade, int levels, long seed,
                      Optional<ResourceId> rare, int rareLevel, long placedAt, long readyAt) {

    public Request {
        Objects.requireNonNull(villager, "villager");
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(rare, "rare");
    }

    public boolean ready(long now) {
        return now >= readyAt;
    }
}
