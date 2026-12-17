package com.devscafe.citymustgrow.common.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.planning.Streets;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Decision {@code historia-das-vilas.md} §4: what a village raised keeps the style of its peak. */
class FallenVillageStylesTest {

    @BeforeAll
    static void bootstrap() {
        // The streets' ground is a set of vanilla blocks.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Village fallenFrom(int peak, int now) {
        var village = Village.found(new VillageId(new UUID(3, 7)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Antiga", 1L, 0L);
        village.raiseLevel(peak);
        while (village.level() > now) {
            village.fallLevel();
        }
        return village;
    }

    @Test
    void a_fallen_city_keeps_its_brick_wall_and_its_cobbles() {
        var village = fallenFrom(VillageLevel.CITY, VillageLevel.TOWN);

        assertThat(LevelCartography.wallStyleOf(village)).contains(Walls.Style.BRICK);
        assertThat(LevelStreets.pavingOf(village)).contains(Streets.Paving.COBBLED);
    }

    @Test
    void a_town_fallen_to_a_village_still_keeps_up_its_palisade_and_its_gravel() {
        var village = fallenFrom(VillageLevel.TOWN, VillageLevel.VILLAGE);

        assertThat(LevelCartography.wallStyleOf(village)).contains(Walls.Style.PALISADE);
        assertThat(LevelStreets.pavingOf(village)).contains(Streets.Paving.GRAVEL);
    }

    @Test
    void a_village_that_never_fell_raises_them_in_the_style_of_its_level() {
        var village = fallenFrom(VillageLevel.WALLED_TOWN, VillageLevel.WALLED_TOWN);

        assertThat(LevelCartography.wallStyleOf(village)).contains(Walls.Style.STONE);
        assertThat(LevelStreets.pavingOf(village)).contains(Streets.Paving.GRAVEL);
    }
}
