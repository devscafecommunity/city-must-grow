package com.devscafe.citymustgrow.core.structure;

/**
 * Who has to get about a structure: how high they stand, the step they take up and the drop they
 * take down, and whether a door stops them. A structure is checked for each of those it is for.
 * (Their width and their ladders come with the structures that need them.)
 */
public record AgentProfile(String name, int height, int stepUp, int maxDrop, boolean opensDoors) {

    public static final AgentProfile VILLAGER = new AgentProfile("villager", 2, 1, 3, true);
    public static final AgentProfile PLAYER = new AgentProfile("player", 2, 1, 3, true);

    public AgentProfile {
        if (height <= 0 || stepUp < 0 || maxDrop < 0) {
            throw new IllegalArgumentException("not an agent: height " + height + ", step " + stepUp + ", drop " + maxDrop);
        }
    }
}
