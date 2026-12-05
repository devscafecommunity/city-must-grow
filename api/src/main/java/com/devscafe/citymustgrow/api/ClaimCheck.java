package com.devscafe.citymustgrow.api;

/**
 * Lets another mod (a claims or protection mod) veto what villages do: it is asked before a tree
 * is felled, a crop harvested or a lot taken, and any check that refuses cancels the action.
 */
@FunctionalInterface
public interface ClaimCheck {

    /** {@code true} if the village may do {@code kind} in {@code area}; {@code false} cancels it. */
    boolean allows(ClaimKind kind, ClaimArea area);
}
