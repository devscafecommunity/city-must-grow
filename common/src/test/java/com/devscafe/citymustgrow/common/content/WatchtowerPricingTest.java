package com.devscafe.citymustgrow.common.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.structure.WatchtowerGenerator;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;

/** Every block a watchtower is built of has a price, in every landscape and at every level. */
class WatchtowerPricingTest {

    private static WorldContent loadShipped() throws URISyntaxException {
        var anyFile = WatchtowerPricingTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            return ContentLoader.load(resources, 2, new ArrayList<String>()::add);
        }
    }

    @Test
    void every_block_of_a_watchtower_is_priced() throws URISyntaxException {
        var content = loadShipped();
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                for (int floors = 1; floors <= WatchtowerGenerator.MAX_FLOORS; floors++) {
                    for (int side = WatchtowerGenerator.MIN_SIZE; side <= WatchtowerGenerator.MAX_SIZE; side += 2) {
                        var recipe = new StructureRecipe(WatchtowerGenerator.TYPE, WatchtowerGenerator.VERSION, side, side,
                                floors, 0, palette, 17L * side + level);
                        var bill = Structures.emit(recipe).orElseThrow().blueprint().bill();

                        assertThat(bill.keySet()).as("priced: " + recipe.id())
                                .allMatch(content.materials().perItem()::containsKey);
                    }
                }
            }
        }
    }
}
