package com.devscafe.citymustgrow.core.bow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FletcheryTest {

    @Test
    void aYewBowDrawsSlowerAndShootsFasterThanAnAshOne() {
        var ash = Bowyer.DEFAULT.wood("ash").orElseThrow();
        var yew = Bowyer.DEFAULT.wood("yew").orElseThrow();
        var ashStats = Fletchery.combine(ash);
        var yewStats = Fletchery.combine(yew);
        assertThat(yewStats.power()).isGreaterThan(ashStats.power());
        assertThat(yewStats.drawTicks()).isGreaterThan(ashStats.drawTicks());
        assertThat(yewStats.durability()).isGreaterThan(ashStats.durability());
    }

    @Test
    void theThreeWoodsOfTheTableAreThere() {
        assertThat(Bowyer.DEFAULT.woods()).hasSize(3).extracting("id").containsExactly("ash", "elm", "yew");
    }

    @Test
    void aWoodWithNoPowerIsRefused() {
        assertThatThrownBy(() -> new BowWood("rotten", 0f, 20, 300)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aWoodWithNoDrawIsRefused() {
        assertThatThrownBy(() -> new BowWood("rotten", 3f, 0, 300)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aWoodWithNoDurabilityIsRefused() {
        assertThatThrownBy(() -> new BowWood("rotten", 3f, 20, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
