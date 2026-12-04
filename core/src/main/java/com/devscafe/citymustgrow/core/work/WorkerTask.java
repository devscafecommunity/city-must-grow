package com.devscafe.citymustgrow.core.work;

/** Something a villager does, one step at a time, until stopped or finished. */
public interface WorkerTask {

    void step();

    /** The worker leaves the job; whatever it holds is handed in. */
    void stop();

    /** Whether the task has nothing left to do (a new one is needed for more work). */
    default boolean finished() {
        return false;
    }
}
