package com.devscafe.citymustgrow.core.structure;

import java.util.List;

/**
 * How one kind of workshop draws its work yard ({@link WorkYard}): how deep the yard is at each
 * grade, and what stands in it. A design places what it can of the workshop's workstations in the
 * yard ({@link WorkYard#station}); the ones it leaves go inside the house, against its walls. It
 * marks where the craftsman works besides its workstation ({@link WorkYard#spot}): the anvil, the
 * targets, the stacks of stone.
 *
 * <p>A design is a pure function of the yard (its size, the door's column, the grade and the
 * yard's seed): the same yard is drawn the same every time. Whatever it builds must pass the
 * {@link VoxelValidator}: nothing hangs in the air, every roof overhangs its walls, and every
 * workstation and spot can be walked to from the street. The way in ({@link WorkYard#door()},
 * every row) stays clear.
 */
public interface WorkshopDesign {

    /** How many rows deep the yard is at this grade (the house has the rest of the lot): 3 at the least. */
    int rows(int grade);

    /** Draws the yard: what the trade works with, and as many of {@code stations} as it places. */
    void draw(WorkYard yard, List<Role> stations);
}
