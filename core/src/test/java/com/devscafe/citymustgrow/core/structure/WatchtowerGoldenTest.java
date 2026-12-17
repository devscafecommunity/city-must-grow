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
 * Watchtowers kept as text, slice by slice, as {@link HouseGoldenTest} keeps houses: a difference
 * is a change of the generator's output, either not meant or worth a new
 * {@link WatchtowerGenerator#VERSION}, the slices then written anew with
 * {@code GOLDEN_UPDATE=1 ./gradlew :core:test --tests '*WatchtowerGoldenTest'}.
 */
class WatchtowerGoldenTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");

    static List<StructureRecipe> recipes() {
        return List.of(
                new StructureRecipe("watchtower", 1, 7, 7, 1, 0, "oak", 1L),
                new StructureRecipe("watchtower", 1, 9, 9, 2, 0, "spruce", 4L),
                new StructureRecipe("watchtower", 1, 8, 11, 3, 0, "oak_brick", 5L),
                new StructureRecipe("watchtower", 1, 11, 11, 2, 0, "dark_oak_stone", 6L),
                new StructureRecipe("watchtower", 1, 9, 9, 2, 0, "sandstone", 8L));
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void a_recipe_gives_the_tower_it_always_gave(StructureRecipe recipe) throws IOException {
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
