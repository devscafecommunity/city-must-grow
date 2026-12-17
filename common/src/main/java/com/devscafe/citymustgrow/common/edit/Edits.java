package com.devscafe.citymustgrow.common.edit;

import com.devscafe.citymustgrow.core.edit.Box;
import com.devscafe.citymustgrow.core.village.Position;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

/** The editor's operations, each one {@link Change} of the world. */
public final class Edits {

    /** No single operation touches more blocks than this: past it the server would stall for seconds. */
    public static final long MAX_BLOCKS = 500_000;

    /** Which blocks of a box an operation writes. */
    public enum Part {
        ALL, WALLS, FACES;

        boolean has(Box box, Position at) {
            return switch (this) {
                case ALL -> true;
                case WALLS -> box.onWall(at);
                case FACES -> box.onFace(at);
            };
        }
    }

    private Edits() {
    }

    /** Whether the editor may write {@code box}: not too big, and all of it loaded. */
    public static Optional<String> refusal(ServerLevel level, Box box) {
        if (box.volume() > MAX_BLOCKS) {
            return Optional.of("%d blocks is more than the %d one edit may touch".formatted(box.volume(), MAX_BLOCKS));
        }
        return Blocks.loaded(level, box) ? Optional.empty() : Optional.of("part of that is not loaded");
    }

    /**
     * Writes {@code state} on the {@code part} of {@code box}, only over the blocks {@code over}
     * accepts, and joins it to what stands beside it.
     */
    public static Change set(ServerLevel level, Box box, Part part, BlockState state, Predicate<BlockInWorld> over) {
        var edit = new Edit(level);
        box.forEach(at -> {
            var pos = Blocks.pos(at);
            if (part.has(box, at) && over.test(new BlockInWorld(level, pos, true))) {
                edit.set(pos, state);
            }
        });
        edit.settle();
        return edit.finish();
    }

    /** How many blocks of {@code box} {@code which} accepts. */
    public static long count(ServerLevel level, Box box, Predicate<BlockInWorld> which) {
        long[] found = {0};
        box.forEach(at -> {
            if (which.test(new BlockInWorld(level, Blocks.pos(at), true))) {
                found[0]++;
            }
        });
        return found[0];
    }

    /** Pastes the clipboard as seen from {@code origin}; without {@code air} its air leaves what stands there. */
    public static Change paste(ServerLevel level, Clipboard clipboard, BlockPos origin, boolean air) {
        var edit = new Edit(level);
        paste(edit, clipboard, origin, air);
        return edit.finish();
    }

    private static void paste(Edit edit, Clipboard clipboard, BlockPos origin, boolean air) {
        var min = origin.offset(clipboard.offset());
        for (var entry : clipboard.entries()) {
            if (air || !entry.state().isAir()) {
                edit.set(min.offset(entry.at()), entry.state(), entry.data());
            }
        }
    }

    /** Moves the blocks of {@code box} by {@code by}, leaving air behind. */
    public static Change move(ServerLevel level, Box box, Vec3i by) {
        var origin = Blocks.pos(box.min());
        var copied = Clipboard.copy(level, box, origin);
        var edit = new Edit(level);
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        box.forEach(at -> edit.set(Blocks.pos(at), air));
        paste(edit, copied, origin.offset(by), true);
        return edit.finish();
    }

    /** Repeats the blocks of {@code box} {@code times} over, each copy one box further along {@code towards}. */
    public static Change stack(ServerLevel level, Box box, int times, Vec3i towards) {
        var origin = Blocks.pos(box.min());
        var copied = Clipboard.copy(level, box, origin);
        var step = new Vec3i(towards.getX() * box.width(), towards.getY() * box.height(), towards.getZ() * box.depth());
        var edit = new Edit(level);
        for (int copy = 1; copy <= times; copy++) {
            paste(edit, copied, origin.offset(step.multiply(copy)), true);
        }
        return edit.finish();
    }

    /** The whole box {@code times} copies of {@code box} along {@code towards} take, itself included. */
    public static Box stacked(Box box, int times, Vec3i towards) {
        return box.grown(towards.getX() * box.width() * times, towards.getY() * box.height() * times,
                towards.getZ() * box.depth() * times);
    }

    /**
     * Saves the blocks of {@code box} as the structure template {@code id}, in the world's
     * {@code generated} folder: the game, and the villages, read it from there at once. The file
     * it was written to, or empty if it could not be.
     */
    public static Optional<Path> save(ServerLevel level, Box box, Identifier id, String author) {
        var manager = level.getServer().getStructureManager();
        var template = manager.getOrCreate(id);
        template.fillFromWorld(level, Blocks.pos(box.min()), new Vec3i(box.width(), box.height(), box.depth()), false, List.of());
        template.setAuthor(author);
        if (!manager.save(id)) {
            return Optional.empty();
        }
        return Optional.of(manager.createAndValidatePathToGeneratedStructure(id, ".nbt"));
    }

    /** The structure template {@code id} (the game's, a data pack's or a saved one) as a clipboard. */
    public static Optional<Clipboard> load(ServerLevel level, Identifier id) {
        return level.getServer().getStructureManager().get(id)
                .flatMap(template -> Clipboard.ofTemplate(template.save(new CompoundTag()),
                        level.registryAccess().lookupOrThrow(Registries.BLOCK)));
    }
}
