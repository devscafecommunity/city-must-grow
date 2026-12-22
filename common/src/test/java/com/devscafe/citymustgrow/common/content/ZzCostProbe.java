package com.devscafe.citymustgrow.common.content;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.structure.*;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class ZzCostProbe {
    @Test
    void probe() throws Exception {
        var anyFile = ZzCostProbe.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new net.minecraft.server.packs.PathPackResources(new net.minecraft.server.packs.PackLocationInfo("citymustgrow",
                net.minecraft.network.chat.Component.literal("test"), net.minecraft.server.packs.repository.PackSource.BUILT_IN,
                java.util.Optional.empty()), root);
        WorldContent content;
        try (var resources = new net.minecraft.server.packs.resources.MultiPackResourceManager(
                net.minecraft.server.packs.PackType.SERVER_DATA, java.util.List.of(pack))) {
            content = ContentLoader.load(resources, 2, problem -> { });
        }
        var pieces = EnumSet.of(Role.TABLE, Role.SEAT, Role.CHEST, Role.CARPET, Role.HEARTH, Role.BOOKSHELF, Role.FURNACE, Role.CRAFTING_TABLE);
        var out = new StringBuilder();
        for (var name : new String[] {"citymustgrow:house", "citymustgrow:improved_house", "citymustgrow:two_storey_house"}) {
            var house = content.buildings().stream().filter(b -> b.id().equals(ResourceId.parse(name))).findFirst().orElseThrow().generated().orElseThrow();
            for (var landscape : Landscape.values()) {
                for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                    var palette = Palettes.forVillage(landscape, level);
                    long minB = Long.MAX_VALUE, maxB = 0, minA = Long.MAX_VALUE, maxA = 0;
                    for (int side = house.minSize(); side <= house.maxSize(); side++) {
                        var recipe = new StructureRecipe(house.type(), HouseGenerator.VERSION, side, side, house.floors(), house.beds(), palette, 31L * side + level);
                        if (!(Structures.generate(recipe) instanceof Outcome.Built built)) continue;
                        var bill = new TreeMap<>(Emission.of(built.plan(), Palettes.find(palette).orElseThrow()).blueprint().bill());
                        long after = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                        var grid = built.plan().grid();
                        for (int y = 1; y < grid.height(); y++) for (int z = 0; z < grid.depth(); z++) for (int x = 0; x < grid.width(); x++) {
                            if (pieces.contains(grid.role(x, y, z))) {
                                bill.merge(Palettes.find(palette).orElseThrow().block(grid.role(x, y, z)), -1L, Long::sum);
                            }
                        }
                        bill.values().removeIf(v -> v <= 0);
                        long before = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                        minB = Math.min(minB, before); maxB = Math.max(maxB, before); minA = Math.min(minA, after); maxA = Math.max(maxA, after);
                    }
                    out.append(String.format("%s %s L%d %s before %d..%d after %d..%d%n", name, landscape, level, palette, minB, maxB, minA, maxA));
                }
            }
        }
        Files.writeString(Path.of(System.getenv("PROBE_OUT")), out);
    }
}
