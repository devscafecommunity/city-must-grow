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
 * Bridges kept as text, slice by slice, as {@link HouseGoldenTest} keeps houses: a difference is a
 * change of the generator's output, either unmeant or worth a new {@link BridgeGenerator#VERSION},
 * the slices then written anew with {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*BridgeGoldenTest'}.
 */
class BridgeGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                new StructureRecipe("bridge", 1, 13, 4, 1, 0, "oak", 1L),
                new StructureRecipe("bridge", 1, 21, 5, 1, 0, "spruce", 2L),
                new StructureRecipe("bridge", 1, 15, 5, 2, 0, "oak", 3L),
                new StructureRecipe("bridge", 1, 33, 5, 2, 0, "oak_stone", 4L),
                new StructureRecipe("bridge", 1, 23, 6, 2, 0, "sandstone", 7L),
                new StructureRecipe("bridge", 1, 29, 6, 3, 0, "birch_stone", 8L),
                new StructureRecipe("bridge", 1, 37, 7, 3, 0, "oak_brick", 5L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_bridge_it_always_gave(StructureRecipe recipe) throws IOException {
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
