package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blueprints read from structure templates ({@code data/<ns>/structure/**.nbt}): the vanilla
 * village pieces by default, any data pack's otherwise. Jigsaw blocks become the block they are
 * meant to turn into ({@code final_state}); structure voids are left out; the first jigsaw that
 * points sideways (the street connection) tells where the front is. Block entity data and
 * entities are not copied (chests come empty, no villagers are spawned).
 */
public final class TemplateBlueprints {

    /** A blueprint and the block states its palette indexes stand for. */
    public record Loaded(Blueprint blueprint, List<BlockState> palette) {
    }

    private final MinecraftServer server;
    private final Map<ResourceId, Optional<Loaded>> cache = new ConcurrentHashMap<>();

    public TemplateBlueprints(MinecraftServer server) {
        this.server = server;
    }

    public Optional<Loaded> find(ResourceId id) {
        return cache.computeIfAbsent(id, this::load);
    }

    private Optional<Loaded> load(ResourceId id) {
        var key = Identifier.tryBuild(id.namespace(), id.path());
        return Optional.ofNullable(key)
                .flatMap(server.getStructureManager()::get)
                .flatMap(template -> read(id, template.save(new CompoundTag())));
    }

    private Optional<Loaded> read(ResourceId id, CompoundTag tag) {
        HolderLookup.RegistryLookup<Block> blocks = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        var size = tag.getListOrEmpty("size");
        var templatePalette = tag.getListOrEmpty("palette").compoundStream()
                .map(state -> NbtUtils.readBlockState(blocks, state))
                .toList();
        if (size.size() != 3 || templatePalette.isEmpty()) {
            CityMustGrow.LOG.warn("structure {} has no single palette; it cannot be built", id);
            return Optional.empty();
        }
        var palette = new ArrayList<BlockState>();
        var indexOf = new HashMap<BlockState, Integer>();
        var placements = new ArrayList<Placement>();
        Facing front = null;
        for (var block : tag.getListOrEmpty("blocks").compoundStream().toList()) {
            var pos = block.getListOrEmpty("pos");
            var templateState = templatePalette.get(block.getIntOr("state", 0));
            boolean jigsaw = templateState.is(Blocks.JIGSAW);
            if (jigsaw && front == null) {
                front = streetSide(templateState);
            }
            var state = jigsaw ? finalState(blocks, block.getCompoundOrEmpty("nbt")) : templateState;
            if (state.is(Blocks.STRUCTURE_VOID)) {
                continue;
            }
            int index = indexOf.computeIfAbsent(state, unused -> {
                palette.add(state);
                return palette.size() - 1;
            });
            placements.add(new Placement(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0), index,
                    state.isAir() ? Placement.Kind.AIR : Placement.Kind.SOLID));
        }
        var items = new HashMap<Integer, ResourceId>();
        for (int index = 0; index < palette.size(); index++) {
            var item = palette.get(index).getBlock().asItem();
            if (item != Items.AIR) {
                var itemKey = BuiltInRegistries.ITEM.getKey(item);
                items.put(index, ResourceId.of(itemKey.getNamespace(), itemKey.getPath()));
            }
        }
        var blueprint = new Blueprint(id, size.getIntOr(0, 1), size.getIntOr(1, 1), size.getIntOr(2, 1), placements,
                items, front != null ? front : Facing.NORTH);
        return Optional.of(new Loaded(blueprint, List.copyOf(palette)));
    }

    private static Facing streetSide(BlockState jigsaw) {
        Direction facing = jigsaw.getValue(JigsawBlock.ORIENTATION).front();
        return switch (facing) {
            case EAST -> Facing.EAST;
            case SOUTH -> Facing.SOUTH;
            case WEST -> Facing.WEST;
            case NORTH -> Facing.NORTH;
            default -> null;
        };
    }

    private static BlockState finalState(HolderLookup<Block> blocks, CompoundTag jigsaw) {
        var raw = jigsaw.getStringOr("final_state", "minecraft:air");
        try {
            return BlockStateParser.parseForBlock(blocks, raw, false).blockState();
        } catch (CommandSyntaxException e) {
            return Blocks.AIR.defaultBlockState();
        }
    }
}
