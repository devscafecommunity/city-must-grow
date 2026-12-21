package com.devscafe.citymustgrow.common.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.building.Style;
import com.devscafe.citymustgrow.core.structure.Emission;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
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
 *
 * <p>A generated id ({@link StructureRecipe}) has no template: its recipe is in the id, and the
 * structure generator raises the same blueprint from it every time, on any server. It is dressed
 * like a template, and whoever asks for a blueprint by its id (builders, repairs, inspections)
 * cannot tell the two apart.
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
        if (StructureRecipe.read(template).isPresent()) {
            return Structures.emit(template).flatMap(emission -> generated(id, emission, look, style));
        }
        var key = Identifier.tryBuild(template.namespace(), template.path());
        return Optional.ofNullable(key)
                .flatMap(server.getStructureManager()::get)
                .flatMap(structure -> read(server.registryAccess().lookupOrThrow(Registries.BLOCK), id,
                        structure.save(new CompoundTag()), look, style));
    }

    /**
     * The template {@code id} read as a builder reads it, undressed, with no server at hand (the
     * world's generation grows a village with it): the same blueprint and palette
     * {@link #find} gives later, so what the generation placed is what the village repairs.
     */
    public static Optional<Loaded> template(HolderLookup.RegistryLookup<Block> blocks,
                                            net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates,
                                            ResourceId id) {
        var key = Identifier.tryBuild(id.namespace(), id.path());
        return Optional.ofNullable(key)
                .flatMap(templates::get)
                .flatMap(structure -> read(blocks, id, structure.save(new CompoundTag()), Optional.empty(), Optional.empty()));
    }

    private static Optional<Loaded> read(HolderLookup.RegistryLookup<Block> blocks, ResourceId id, CompoundTag tag, Optional<Look> look,
                                         Optional<Style> style) {
        var size = tag.getListOrEmpty("size");
        var templatePalette = tag.getListOrEmpty("palette").compoundStream()
                .map(state -> NbtUtils.readBlockState(blocks, state))
                .toList();
        if (size.size() != 3 || templatePalette.isEmpty()) {
            CityMustGrow.LOG.warn("structure {} has no single palette; it cannot be built", id);
            return Optional.empty();
        }
        var blueprint = new Assembly();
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
            blueprint.add(x, y, z, state, kindOf(state));
        }
        return Optional.of(blueprint.loaded(id, size.getIntOr(0, 1), size.getIntOr(1, 1), size.getIntOr(2, 1),
                front != null ? front : Facing.NORTH));
    }

    /**
     * The blueprint the structure generator gave, its block states read as the game writes them and
     * dressed in the village's look. Its steps keep the kind the generator gave them: it knows a
     * door from a wall by what the cell is for, not by its block.
     */
    private Optional<Loaded> generated(ResourceId id, Emission emission, Optional<Look> look, Optional<Style> style) {
        HolderLookup.RegistryLookup<Block> blocks = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        var states = new ArrayList<BlockState>();
        for (var written : emission.states()) {
            try {
                states.add(BlockStateParser.parseForBlock(blocks, written, false).blockState());
            } catch (CommandSyntaxException e) {
                CityMustGrow.LOG.warn("generated structure {} asks for {}, which is no block state here; it cannot be built",
                        id, written);
                return Optional.empty();
            }
        }
        var generated = emission.blueprint();
        var blueprint = new Assembly();
        for (var placement : generated.placements()) {
            if (placement.state() == Placement.NO_STATE) {
                blueprint.add(placement);
                continue;
            }
            var raw = states.get(placement.state());
            var state = look.map(dress -> dressed(raw, placement.x(), placement.y(), placement.z(), dress, style)).orElse(raw);
            blueprint.add(placement.x(), placement.y(), placement.z(), state, placement.kind());
        }
        return Optional.of(blueprint.loaded(id, generated.width(), generated.height(), generated.depth(), generated.front()));
    }

    /** A blueprint being put together: its placements and the palette they index, each state once. */
    private static final class Assembly {

        private final List<BlockState> palette = new ArrayList<>();
        private final Map<BlockState, Integer> indexOf = new HashMap<>();
        private final List<Placement> placements = new ArrayList<>();

        void add(int x, int y, int z, BlockState state, Placement.Kind kind) {
            int index = indexOf.computeIfAbsent(state, unused -> {
                palette.add(state);
                return palette.size() - 1;
            });
            placements.add(new Placement(x, y, z, index, kind));
        }

        /** A step that places no block of the palette (levelling the ground). */
        void add(Placement placement) {
            placements.add(placement);
        }

        /** The blueprint, each palette state costing the item its block is placed from, if it has one. */
        Loaded loaded(ResourceId id, int width, int height, int depth, Facing front) {
            var items = new HashMap<Integer, ResourceId>();
            for (int index = 0; index < palette.size(); index++) {
                var item = palette.get(index).getBlock().asItem();
                if (item != Items.AIR) {
                    var itemKey = BuiltInRegistries.ITEM.getKey(item);
                    items.put(index, ResourceId.of(itemKey.getNamespace(), itemKey.getPath()));
                }
            }
            return new Loaded(new Blueprint(id, width, height, depth, placements, items, front), List.copyOf(palette));
        }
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
