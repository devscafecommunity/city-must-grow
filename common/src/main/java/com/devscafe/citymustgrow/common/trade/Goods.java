package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Translation between core resource ids and vanilla items. */
public final class Goods {

    private Goods() {
    }

    public static Optional<Item> item(ResourceId id) {
        return Optional.ofNullable(Identifier.tryBuild(id.namespace(), id.path()))
                .flatMap(BuiltInRegistries.ITEM::getOptional)
                .filter(item -> item != Items.AIR);
    }

    /** The item a client named, if it is one: ids from the network are untrusted text. */
    public static Optional<Item> item(String raw) {
        try {
            return item(ResourceId.parse(raw));
        } catch (IllegalArgumentException malformed) {
            return Optional.empty();
        }
    }

    public static ResourceId id(Item item) {
        var key = BuiltInRegistries.ITEM.getKey(item);
        return ResourceId.of(key.getNamespace(), key.getPath());
    }
}
