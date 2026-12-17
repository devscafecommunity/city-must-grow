package com.devscafe.citymustgrow.common.edit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;

/** Every builder's {@link EditSession}, by who they are; the console and command blocks share one. */
public final class EditSessions {

    private static final UUID CONSOLE = new UUID(0, 0);

    private final Map<UUID, EditSession> sessions = new HashMap<>();

    public EditSession of(UUID builder) {
        return sessions.computeIfAbsent(builder, unused -> new EditSession());
    }

    public EditSession of(CommandSourceStack source) {
        var entity = source.getEntity();
        return of(entity == null ? CONSOLE : entity.getUUID());
    }

    /** Forgets everything: the worlds the changes were made in are gone. */
    public void clear() {
        sessions.clear();
    }
}
