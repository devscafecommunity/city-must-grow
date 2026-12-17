package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

/** Item tags of the running server as {@link ItemGroups}. */
public final class LevelItemGroups implements ItemGroups {

    @Override
    public boolean contains(ResourceId group, ResourceId item) {
        var groupKey = Identifier.tryBuild(group.namespace(), group.path());
        var itemKey = Identifier.tryBuild(item.namespace(), item.path());
        if (groupKey == null || itemKey == null) {
            return false;
        }
        var tag = TagKey.create(Registries.ITEM, groupKey);
        return BuiltInRegistries.ITEM.get(itemKey).map(holder -> holder.is(tag)).orElse(false);
    }

    /** One item of the tag {@code group}, always the same one (the first by name), if it has any. */
    public static java.util.Optional<ResourceId> first(ResourceId group) {
        var groupKey = Identifier.tryBuild(group.namespace(), group.path());
        if (groupKey == null) {
            return java.util.Optional.empty();
        }
        return BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM, groupKey)).stream()
                .flatMap(net.minecraft.core.HolderSet::stream)
                .flatMap(holder -> holder.unwrapKey().stream())
                .map(key -> ResourceId.of(key.identifier().getNamespace(), key.identifier().getPath()))
                .sorted()
                .findFirst();
    }
}
