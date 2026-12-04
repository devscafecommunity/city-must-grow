package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;

/** One place where a worker works until it is {@linkplain #finished() finished} (a tree, a crop). */
public interface Worksite {

    /** Where the worker must stand (approximately) to work here. */
    Position location();

    /** Does one unit of work; returns what it yielded, possibly nothing. */
    Map<ResourceId, Integer> workOnce();

    boolean finished();

    /** Called once when all work here is done (e.g. replant a sapling). */
    default void complete() {
    }
}
