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
 * Garrisons kept as text, slice by slice, as the houses are ({@link HouseGoldenTest}): a difference
 * is a change of the generator's output, either unmeant or worth a new {@link GarrisonGenerator#VERSION}
 * and slices written anew with {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*GarrisonGoldenTest'}.
 */
class GarrisonGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        int v = GarrisonGenerator.VERSION;
        return List.of(
                new StructureRecipe("garrison", v, 11, 13, 1, 3, "oak", 1L),
                new StructureRecipe("garrison", v, 15, 19, 1, 6, "spruce_stone", 2L),
                new StructureRecipe("garrison", v, 21, 17, 2, 10, "oak_brick", 3L),
                new StructureRecipe("garrison", v, 17, 21, 2, 8, "sandstone", 4L),
                new StructureRecipe("garrison", v, 21, 25, 1, 12, "birch", 5L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_garrison_it_always_gave(StructureRecipe recipe) throws IOException {
        var plan = ((Outcome.Built) Structures.generate(recipe)).plan();
        var text = recipe.id() + "\nfront " + plan.front() + "\n" + plan.anchors() + "\n" + plan.grid().render();
        var file = GOLDEN.resolve(recipe.id().path().replace('/', '_') + ".txt");
        if (System.getenv("GOLDEN_UPDATE") != null) {
            Files.createDirectories(GOLDEN);
            Files.writeString(file, text, StandardCharsets.UTF_8);
        }

        assertThat(file).exists();
        assertThat(text).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
    }
}
