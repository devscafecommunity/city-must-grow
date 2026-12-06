package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.building.Style;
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
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blueprints read from structure templates ({@code data/<ns>/structure/**.nbt}): the vanilla
 * village pieces by default, any data pack's otherwise. Jigsaw blocks become the block they are
 * meant to turn into ({@code final_state}); structure voids are left out; the first jigsaw that
 * points sideways (the street connection) tells where the front is. Block entity data and
 * entities are not copied (chests come empty, no villagers are spawned).
 *
 * <p>Blocks are sorted for the build order (R2.7): what goes in once the body stands (doors, beds,
 * torches, workstations, anything with a block entity or that hangs on something) is a
 * {@link Placement.Kind#DETAIL}. A dressed id ({@link Look}, R2.13) reads the template under it and
 * swaps its blocks for the village's style and colour, so its bill and its items follow.
 */
public final class TemplateBlueprints {

    /** A blueprint and the block states its palette indexes stand for. */
    public record Loaded(Blueprint blueprint, List<BlockState> palette) {
    }

    private final MinecraftServer server;
    private final Map<ResourceId, Optional<Loaded>> cache = new ConcurrentHashMap<>();
    private volatile VillageStyles styles;

    public TemplateBlueprints(MinecraftServer server) {
        this.server = server;
    }

    /** The data packs' building styles, read on first use. */
    public VillageStyles styles() {
        var loaded = styles;
        if (loaded == null) {
            loaded = VillageStyles.load(server.getResourceManager());
            styles = loaded;
        }
        return loaded;
    }

    public Optional<Loaded> find(ResourceId id) {
        return cache.computeIfAbsent(id, this::load);
    }

    private Optional<Loaded> load(ResourceId id) {
        var template = Look.template(id);
        var look = Look.read(id);
        if (!template.equals(id) && look.isEmpty()) {
            return Optional.empty();
        }
        var style = look.flatMap(found -> styles().find(found.style()));
        var key = Identifier.tryBuild(template.namespace(), template.path());
        return Optional.ofNullable(key)
                .flatMap(server.getStructureManager()::get)
                .flatMap(structure -> read(id, structure.save(new CompoundTag()), look, style));
    }

    private Optional<Loaded> read(ResourceId id, CompoundTag tag, Optional<Look> look, Optional<Style> style) {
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
            var raw = jigsaw ? finalState(blocks, block.getCompoundOrEmpty("nbt")) : templateState;
            if (raw.is(Blocks.STRUCTURE_VOID)) {
                continue;
            }
            int x = pos.getIntOr(0, 0);
            int y = pos.getIntOr(1, 0);
            int z = pos.getIntOr(2, 0);
            var state = look.map(dress -> dressed(raw, x, y, z, dress, style)).orElse(raw);
            int index = indexOf.computeIfAbsent(state, unused -> {
                palette.add(state);
                return palette.size() - 1;
            });
            placements.add(new Placement(x, y, z, index, kindOf(state)));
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

    /** The block the look puts in place of {@code state} at the template's {@code (x, y, z)}, shaped alike. */
    private static BlockState dressed(BlockState state, int x, int y, int z, Look look, Optional<Style> style) {
        if (state.isAir()) {
            return state;
        }
        var key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var id = ResourceId.of(key.getNamespace(), key.getPath());
        var dressed = look.dress(id, x, y, z, style);
        if (dressed.equals(id)) {
            return state;
        }
        return BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(dressed.namespace(), dressed.path()))
                .map(block -> block.withPropertiesOf(state))
                .orElse(state);
    }

    /**
     * Air makes room; a block with a block entity or a point of interest (beds, workstations, the
     * bell), a door, a light, a carpet, a plant, a ladder or a switch is a detail, put in once the
     * body stands (R2.7); the rest is the body.
     */
    static Placement.Kind kindOf(BlockState state) {
        if (state.isAir()) {
            return Placement.Kind.AIR;
        }
        var block = state.getBlock();
        boolean detail = state.hasBlockEntity() || PoiTypes.hasPoi(state)
                || block instanceof DoorBlock || block instanceof BaseTorchBlock || block instanceof LanternBlock
                || block instanceof FlowerPotBlock || block instanceof CarpetBlock || block instanceof VegetationBlock
                || block instanceof LadderBlock || block instanceof ButtonBlock || block instanceof LeverBlock
                || block instanceof BasePressurePlateBlock || block instanceof TrapDoorBlock;
        return detail ? Placement.Kind.DETAIL : Placement.Kind.SOLID;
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
