package com.devscafe.citymustgrow.common.edit;

import com.devscafe.citymustgrow.core.edit.Box;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Blocks copied to be pasted elsewhere: a box of them, and where the box stood from whoever copied
 * it ({@code offset}, of its lowest corner), so pasting puts it the same way from whoever pastes.
 * Turning and flipping go round that same point. Entities are not copied.
 */
public record Clipboard(Vec3i size, BlockPos offset, List<Entry> entries) {

    /** A block of the clipboard, {@code at} counted from the box's lowest corner. */
    public record Entry(BlockPos at, BlockState state, Optional<CompoundTag> data) {
    }

    public Clipboard {
        entries = List.copyOf(entries);
    }

    /** The blocks of {@code box} as they stand, seen from {@code origin}. */
    public static Clipboard copy(ServerLevel level, Box box, BlockPos origin) {
        var min = Blocks.pos(box.min());
        var entries = new ArrayList<Entry>();
        box.forEach(at -> {
            var pos = Blocks.pos(at);
            entries.add(new Entry(pos.subtract(min), level.getBlockState(pos), Edit.dataAt(level, pos)));
        });
        return new Clipboard(new Vec3i(box.width(), box.height(), box.depth()), min.subtract(origin), entries);
    }

    /**
     * A structure template as the game saves it ({@code StructureTemplate.save}), its lowest corner
     * where whoever pastes stands. Empty if it has no blocks to read.
     */
    public static Optional<Clipboard> ofTemplate(CompoundTag saved, HolderGetter<Block> blocks) {
        var size = saved.getListOrEmpty("size");
        var palette = saved.getListOrEmpty("palette");
        if (palette.isEmpty()) {
            // A template with several looks: the first is as good as any to edit.
            palette = saved.getListOrEmpty("palettes").getListOrEmpty(0);
        }
        var states = palette.compoundStream().map(state -> NbtUtils.readBlockState(blocks, state)).toList();
        if (size.size() != 3 || states.isEmpty()) {
            return Optional.empty();
        }
        var entries = new ArrayList<Entry>();
        saved.getListOrEmpty("blocks").compoundStream().forEach(block -> {
            var pos = block.getListOrEmpty("pos");
            int state = block.getIntOr("state", 0);
            if (state >= 0 && state < states.size()) {
                var data = block.getCompound("nbt").map(CompoundTag::copy);
                entries.add(new Entry(new BlockPos(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0)),
                        states.get(state), data));
            }
        });
        return Optional.of(new Clipboard(new Vec3i(size.getIntOr(0, 1), size.getIntOr(1, 1), size.getIntOr(2, 1)),
                BlockPos.ZERO, entries));
    }

    public int volume() {
        return size.getX() * size.getY() * size.getZ();
    }

    /** Where the clipboard's box falls when pasted by someone standing at {@code origin}. */
    public Box boxAt(BlockPos origin) {
        var min = origin.offset(offset);
        return Box.between(Blocks.position(min), Blocks.position(min.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1)));
    }

    /** Turned about whoever copied it, clockwise seen from above. */
    public Clipboard turned(Rotation rotation) {
        return transformed(Mirror.NONE, rotation);
    }

    /** Flipped across whoever copied it. */
    public Clipboard flipped(Mirror mirror) {
        return transformed(mirror, Rotation.NONE);
    }

    // NeoForge deprecates the level-less rotate; a clipboard has no level to ask.
    @SuppressWarnings("deprecation")
    private Clipboard transformed(Mirror mirror, Rotation rotation) {
        if (mirror == Mirror.NONE && rotation == Rotation.NONE) {
            return this;
        }
        var far = offset.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1);
        var one = StructureTemplate.transform(offset, mirror, rotation, BlockPos.ZERO);
        var other = StructureTemplate.transform(far, mirror, rotation, BlockPos.ZERO);
        var min = new BlockPos(Math.min(one.getX(), other.getX()), offset.getY(), Math.min(one.getZ(), other.getZ()));
        var turned = new ArrayList<Entry>(entries.size());
        for (var entry : entries) {
            var at = StructureTemplate.transform(offset.offset(entry.at()), mirror, rotation, BlockPos.ZERO).subtract(min);
            turned.add(new Entry(at, entry.state().mirror(mirror).rotate(rotation), entry.data()));
        }
        boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        var newSize = quarter ? new Vec3i(size.getZ(), size.getY(), size.getX()) : size;
        return new Clipboard(newSize, min, turned);
    }
}
