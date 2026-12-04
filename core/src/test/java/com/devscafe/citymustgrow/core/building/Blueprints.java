package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Small blueprints for tests: a solid box with an air interior, palette 0 = air, 1 = planks. */
final class Blueprints {

    static final ResourceId ID = ResourceId.parse("citymustgrow:test_hut");
    static final ResourceId PLANKS = ResourceId.parse("oak_planks");

    private Blueprints() {
    }

    static Blueprint hut(int width, int height, int depth, Facing front) {
        var placements = new ArrayList<Placement>();
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < depth; z++) {
                for (int x = 0; x < width; x++) {
                    boolean shell = y == 0 || y == height - 1 || x == 0 || z == 0 || x == width - 1 || z == depth - 1;
                    placements.add(new Placement(x, y, z, shell ? 1 : 0, shell ? Placement.Kind.SOLID : Placement.Kind.AIR));
                }
            }
        }
        return new Blueprint(ID, width, height, depth, List.copyOf(placements), Map.of(1, PLANKS), front);
    }
}
