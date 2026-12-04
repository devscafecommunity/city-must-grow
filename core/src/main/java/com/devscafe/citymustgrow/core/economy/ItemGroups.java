package com.devscafe.citymustgrow.core.economy;

import com.devscafe.citymustgrow.api.ResourceId;

/** Port: item tag membership ({@code minecraft:logs} contains {@code minecraft:birch_log}). */
@FunctionalInterface
public interface ItemGroups {

    boolean contains(ResourceId group, ResourceId item);
}
