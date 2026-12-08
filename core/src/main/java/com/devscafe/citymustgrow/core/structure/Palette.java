package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Facing;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The block each {@link Role} is made of: the one place a generated structure meets real blocks.
 * A block is written as the game reads it ({@code minecraft:oak_stairs[facing=east]}); the block's
 * id alone is what it costs.
 */
public record Palette(String key, Map<Role, ResourceId> blocks) {

    public static final String AIR = "minecraft:air";

    public Palette {
        Objects.requireNonNull(key, "key");
        var copy = new EnumMap<Role, ResourceId>(Role.class);
        copy.putAll(blocks);
        for (var role : Role.values()) {
            if (role.built() && !copy.containsKey(role)) {
                throw new IllegalArgumentException("palette " + key + " has no block for " + role);
            }
        }
        blocks = java.util.Collections.unmodifiableMap(copy);
    }

    /** The block a built role is made of. */
    public ResourceId block(Role role) {
        return Objects.requireNonNull(blocks.get(role), () -> "no block for " + role);
    }

    /** The block state of a cell, turned as its facing says. */
    public String state(Role role, Facing facing) {
        if (!role.built()) {
            return AIR;
        }
        var block = block(role).toString();
        var turned = facing.name().toLowerCase(Locale.ROOT);
        return switch (role) {
            case ROOF -> block + "[facing=" + turned + "]";
            case DOOR_LOWER -> block + "[facing=" + turned + ",half=lower]";
            case DOOR_UPPER -> block + "[facing=" + turned + ",half=upper]";
            case BED_HEAD -> block + "[facing=" + turned + ",part=head]";
            case BED_FOOT -> block + "[facing=" + turned + ",part=foot]";
            default -> block;
        };
    }
}
