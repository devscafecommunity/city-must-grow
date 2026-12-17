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
 * Houses kept as text, slice by slice, to see what a change to the generator does to them. A
 * difference here is a change of the generator's output: either it was not meant, or
 * {@link HouseGenerator#VERSION} goes up (what villages already built keeps the old recipe) and the
 * slices are written anew with {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*HouseGoldenTest'}.
 */
class HouseGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                new StructureRecipe("house", 6, 7, 7, "oak", 1L),
                new StructureRecipe("house", 6, 7, 9, "oak", 2L),
                new StructureRecipe("house", 6, 9, 7, "spruce", 3L),
                new StructureRecipe("house", 6, 8, 7, "birch", 4L),
                new StructureRecipe("house", 6, 11, 11, "oak", 5L),
                new StructureRecipe("house", 6, 7, 9, 1, 2, "oak_stone", 2L),
                new StructureRecipe("house", 6, 7, 11, 2, 4, "oak_brick", 2L),
                new StructureRecipe("house", 6, 9, 11, 2, 4, "sandstone", 6L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_house_it_always_gave(StructureRecipe recipe) throws IOException {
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
