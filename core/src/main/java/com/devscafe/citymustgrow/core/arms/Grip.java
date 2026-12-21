package com.devscafe.citymustgrow.core.arms;

/** How a hand holds what is in it (decision armas-e-maos §3). */
public enum Grip {
    /** Nothing in the hand. */
    EMPTY,
    /** Something that is not a weapon: a torch, a tool, a block. */
    ITEM,
    /** A weapon wielded in one hand: may be wielded in the off hand too. */
    ONE_HAND,
    /** A weapon that asks both hands: anything in the off hand encumbers it. */
    TWO_HANDS,
    /** A shield. */
    SHIELD,
    /** A bow, a crossbow, a throwing weapon: the vanilla hands. */
    RANGED
}
