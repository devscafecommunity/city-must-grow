package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Placement;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * A plan turned into what the village builds: a {@link Blueprint} under the recipe's id, and the
 * block state each of its palette indexes stands for, written as the game reads it. The body is
 * {@link Placement.Kind#SOLID}, doors, beds and lights are {@link Placement.Kind#DETAIL}, what is
 * kept free is {@link Placement.Kind#AIR} and the land made up beside it
 * {@link Placement.Kind#FILL}; the build order does the rest.
 *
 * <p>The blueprint's items are the blocks' own ids, which is right for every block of the palettes
 * so far; the game's side reads them again from its registry.
 */
public record Emission(Blueprint blueprint, List<String> states) {

    public Emission {
        states = List.copyOf(states);
    }

    public static Emission of(StructurePlan plan, Palette palette) {
        var grid = plan.grid();
        var states = new ArrayList<String>();
        var items = new TreeMap<Integer, ResourceId>();
        var placements = new ArrayList<Placement>();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    var role = grid.role(x, y, z);
                    if (role == Role.OUTSIDE) {
                        continue;
                    }
                    if (role == Role.GROUND) {
                        placements.add(new Placement(x, y, z, Placement.NO_STATE, Placement.Kind.FILL));
                        continue;
                    }
                    var state = palette.state(role, grid.facing(x, y, z));
                    int index = states.indexOf(state);
                    if (index < 0) {
                        index = states.size();
                        states.add(state);
                        if (role.built()) {
                            items.put(index, palette.block(role));
                        }
                    }
                    placements.add(new Placement(x, y, z, index, !role.built() ? Placement.Kind.AIR
                            : role.detail() ? Placement.Kind.DETAIL : Placement.Kind.SOLID));
                }
            }
        }
        return new Emission(new Blueprint(plan.recipe().id(), grid.width(), grid.height(), grid.depth(), placements,
                items, plan.front()), states);
    }
}
