package com.devscafe.citymustgrow.core.kernel;

/** Lets the owner of a scheduled job stop it. Safe to call from inside the job itself. */
@FunctionalInterface
public interface JobHandle {

    void cancel();
}
