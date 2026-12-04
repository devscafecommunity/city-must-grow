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
}
