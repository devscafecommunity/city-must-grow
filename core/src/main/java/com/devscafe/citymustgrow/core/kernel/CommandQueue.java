package com.devscafe.citymustgrow.core.kernel;

import java.util.Objects;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

/**
 * Hand-off point between pure computation (possibly on worker threads) and the server thread.
 *
 * <p>Producers {@link #submit} commands from any thread; the server thread {@link #drain}s a
 * bounded number per tick and applies them to the world. This is the only place where
 * off-thread results cross into game state.
 */
public final class CommandQueue<C> {

    private final Queue<C> pending = new ConcurrentLinkedQueue<>();

    public void submit(C command) {
        pending.add(Objects.requireNonNull(command, "command"));
    }

    /** Applies up to {@code max} commands in submission order; returns how many were applied. */
    public int drain(int max, Consumer<? super C> applier) {
        int applied = 0;
        C command;
        while (applied < max && (command = pending.poll()) != null) {
            applier.accept(command);
            applied++;
        }
        return applied;
    }

    public int size() {
        return pending.size();
    }
}
