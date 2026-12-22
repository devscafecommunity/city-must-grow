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
 * id alone is what it costs. A {@code flatRoofed} palette is for where it never rains: its
 * structures end in a flat roof of {@link Role#RIDGE} blocks instead of two slopes.
 */
public record Palette(String key, Map<Role, ResourceId> blocks, boolean flatRoofed) {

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

    /** A palette for a roof of two slopes. */
    public Palette(String key, Map<Role, ResourceId> blocks) {
        this(key, blocks, false);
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
            case ROOF, AWNING, STEP, MASONRY_STAIR, GATE -> block + "[facing=" + turned + "]";
            case CORBEL -> block + "[facing=" + turned + ",half=top]";
            case STAINED -> block + (facing.dx() == 0 ? "[east=true,west=true]" : "[north=true,south=true]");
            // Open, so it stands against the wall it is beside rather than lying over the cell.
            case SHUTTER -> block + "[facing=" + turned + ",half=bottom,open=true]";
            case LEDGE -> block + "[type=top]";
            case BLAST_FURNACE, SMOKER, FURNACE, LOOM, STONECUTTER -> block + "[facing=" + turned + "]";
            // Standing on the floor, not hung on a wall.
            case GRINDSTONE -> block + "[face=floor,facing=" + turned + "]";
            case LUMBER -> block + (facing.dx() == 0 ? "[axis=z]" : "[axis=x]");
            case ANVIL -> block + "[facing=" + turned + "]";
            // Wet: it is laid within reach of its channel.
            case FARMLAND -> block + "[moisture=7]";
            // Shut, against the top of its cell: flush with the floor it lies in.
            case HATCH -> block + "[facing=" + turned + ",half=top,open=false]";
            // Leaves no tree holds would wither: these are planted to stay.
            case BUSH -> block(role).path().endsWith("_leaves") ? block + "[persistent=true]" : block;
            // A pane joins the wall it is in: it runs across the way it looks out.
            case WINDOW -> block + (facing.dx() == 0 ? "[east=true,west=true]" : "[north=true,south=true]");
            case INNER_DOOR_LOWER -> block + "[facing=" + turned + ",half=lower]";
            case INNER_DOOR_UPPER -> block + "[facing=" + turned + ",half=upper]";
            case LAMP -> block + "[hanging=true]";
            case SHELF -> block + "[facing=" + turned + "]";
            case DOOR_LOWER -> block + "[facing=" + turned + ",half=lower]";
            case DOOR_UPPER -> block + "[facing=" + turned + ",half=upper]";
            case TABLE -> block + "[type=top]";
            case SEAT, CHEST -> block + "[facing=" + turned + "]";
            // Laid, not lit: an open fire is not left burning beside a wooden house.
            case HEARTH -> block + "[lit=false]";
            case BED_HEAD -> block + "[facing=" + turned + ",part=head]";
            case BED_FOOT -> block + "[facing=" + turned + ",part=foot]";
            default -> block;
        };
    }
}
