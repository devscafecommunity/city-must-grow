package com.devscafe.citymustgrow.common.edit;

import com.devscafe.citymustgrow.core.edit.Box;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * What one builder has in hand: the two corners picked, the clipboard, and the changes made, to
 * undo and redo. Not saved: it lasts while the server runs.
 */
public final class EditSession {

    /** This many changes back can be undone. */
    public static final int HISTORY = 30;

    private ResourceKey<Level> dimension;
    private BlockPos first;
    private BlockPos second;
    private Clipboard clipboard;
    private final Deque<Change> done = new ArrayDeque<>();
    private final Deque<Change> undone = new ArrayDeque<>();

    /** Picks a corner; a corner picked in another dimension forgets the one picked before. */
    public void pick(boolean isFirst, ResourceKey<Level> in, BlockPos pos) {
        if (!in.equals(dimension)) {
            dimension = in;
            first = null;
            second = null;
        }
        if (isFirst) {
            first = pos.immutable();
        } else {
            second = pos.immutable();
        }
    }

    public void deselect() {
        first = null;
        second = null;
    }

    /** The box selected in this dimension, once both corners are picked there. */
    public Optional<Box> selection(ResourceKey<Level> in) {
        if (first == null || second == null || !in.equals(dimension)) {
            return Optional.empty();
        }
        return Optional.of(Box.between(Blocks.position(first), Blocks.position(second)));
    }

    /** Selects {@code box}: what a moved or grown selection becomes. */
    public void select(ResourceKey<Level> in, Box box) {
        dimension = in;
        first = Blocks.pos(box.min());
        second = Blocks.pos(box.max());
    }

    public Optional<Clipboard> clipboard() {
        return Optional.ofNullable(clipboard);
    }

    public void clipboard(Clipboard copied) {
        clipboard = copied;
    }

    /** Remembers a change made, to undo; a new change leaves nothing to redo. */
    public void remember(Change change) {
        if (change.isEmpty()) {
            return;
        }
        done.push(change);
        while (done.size() > HISTORY) {
            done.removeLast();
        }
        undone.clear();
    }

    /** The last change made, now to be undone by the caller (and redone later). */
    public Optional<Change> undo() {
        var change = Optional.ofNullable(done.poll());
        change.ifPresent(undone::push);
        return change;
    }

    /** The last change undone, now to be made again by the caller. */
    public Optional<Change> redo() {
        var change = Optional.ofNullable(undone.poll());
        change.ifPresent(done::push);
        return change;
    }

    public int undoable() {
        return done.size();
    }
}
