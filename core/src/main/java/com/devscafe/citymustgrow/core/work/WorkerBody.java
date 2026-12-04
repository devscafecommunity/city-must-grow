package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.core.village.Position;

/** Port: the villager doing the work, as far as a task needs to know it. */
public interface WorkerBody {

    Position position();

    /** Asks the villager to walk towards {@code target}; called repeatedly while walking. */
    void walkTo(Position target);

    boolean isNear(Position target, double distance);
}
