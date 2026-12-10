package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Storehouses kept as text, slice by slice, as {@link HouseGoldenTest} keeps houses: a difference is
 * a change of the generator's output, either not meant or worth a new
 * {@link StorehouseGenerator#VERSION} (slices written anew with
 * {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*StorehouseGoldenTest'}).
 */
class StorehouseGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                new StructureRecipe("storehouse", 1, 9, 13, 1, 0, "oak", 1L),
                new StructureRecipe("storehouse", 1, 12, 16, 1, 0, "spruce_stone", 2L),
                new StructureRecipe("storehouse", 1, 17, 13, 2, 0, "oak_brick", 3L),
                new StructureRecipe("storehouse", 1, 15, 21, 2, 0, "dark_oak", 4L),
                new StructureRecipe("storehouse", 1, 14, 18, 1, 0, "sandstone", 5L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_storehouse_it_always_gave(StructureRecipe recipe) throws IOException {
        var plan = ((Outcome.Built) Structures.generate(recipe)).plan();
        var text = recipe.id() + "\nfront " + plan.front() + "\n" + plan.grid().render();
        var file = GOLDEN.resolve(recipe.id().path().replace('/', '_') + ".txt");
        if (System.getenv("GOLDEN_UPDATE") != null) {
            Files.createDirectories(GOLDEN);
            Files.writeString(file, text, StandardCharsets.UTF_8);
        }

        assertThat(file).exists();
        assertThat(text).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
    }
}
