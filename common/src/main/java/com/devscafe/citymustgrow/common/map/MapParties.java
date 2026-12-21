package com.devscafe.citymustgrow.common.map;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;

/**
 * Who else moves on the kingdom's map (decision mapa-do-reino, «Grupos no mapa»): the server side
 * of the extension point. A system with bodies on the move of a kind of its own (bandits, a war
 * band, an army, a military caravan) registers a source here; every sending of the map asks each
 * source for its parties in the dimension, and the client draws each by its kind's look
 * ({@code client.map.MarkerKinds}). Nothing registers one yet.
 */
public final class MapParties {

    private static final List<Function<ServerLevel, List<KingdomMap.Party>>> SOURCES = new CopyOnWriteArrayList<>();

    private MapParties() {
    }

    /** Adds a source of parties: asked every sending of the map, it must be quick. */
    public static void register(Function<ServerLevel, List<KingdomMap.Party>> source) {
        SOURCES.add(source);
    }

    /** Every registered source's parties in {@code level}, in the order the sources were registered. */
    public static List<KingdomMap.Party> in(ServerLevel level) {
        var parties = new ArrayList<KingdomMap.Party>();
        SOURCES.forEach(source -> parties.addAll(source.apply(level)));
        return parties;
    }
}
