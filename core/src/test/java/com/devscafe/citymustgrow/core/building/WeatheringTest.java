package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class WeatheringTest {

    @Test
    void stone_wears_into_its_mossy_or_cracked_kin_now_and_then() {
        var cobble = ResourceId.parse("cobblestone");

        long worn = LongStream.range(0, 1_000).filter(noise -> Weathering.worn(cobble, noise).isPresent()).count();

        assertThat(worn).isEqualTo(1_000L * Weathering.WEAR_PERCENT / 100);
        assertThat(Weathering.worn(cobble, 0)).contains(ResourceId.parse("mossy_cobblestone"));
        assertThat(Weathering.worn(ResourceId.parse("stone_bricks"), 0)).contains(ResourceId.parse("cracked_stone_bricks"));
    }

    @Test
    void wood_glass_and_worn_stone_do_not_wear() {
        assertThat(Weathering.wears(ResourceId.parse("oak_planks"))).isFalse();
        assertThat(Weathering.worn(ResourceId.parse("glass"), 0)).isEmpty();
        assertThat(Weathering.worn(ResourceId.parse("mossy_cobblestone"), 0)).isEmpty();
        assertThat(Weathering.worn(ResourceId.parse("othermod:cobblestone"), 0)).isEmpty();
    }
}
