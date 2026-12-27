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

    @Test
    void aSinewStringTakesMorePowerAndUsesThanPlantFibre() {
        var ash = Bowyer.DEFAULT.wood("ash").orElseThrow();
        var plantFiber = Bowyer.DEFAULT.string("plant_fiber").orElseThrow();
        var sinew = Bowyer.DEFAULT.string("sinew").orElseThrow();
        var common = new com.devscafe.citymustgrow.core.weapon.Quality("common", 1.0, 1.0, 1.0);
        var plain = Fletchery.combine(ash, plantFiber, common);
        var sinewed = Fletchery.combine(ash, sinew, common);
        assertThat(sinewed.power()).isGreaterThan(plain.power());
        assertThat(sinewed.durability()).isGreaterThan(plain.durability());
        assertThat(sinewed.drawTicks()).isEqualTo(plain.drawTicks());
    }

    @Test
    void aMasterworkQualityShortensTheDrawAndAddsPowerAndUsesOverCommon() {
        var yew = Bowyer.DEFAULT.wood("yew").orElseThrow();
        var silk = Bowyer.DEFAULT.string("silk").orElseThrow();
        var common = new com.devscafe.citymustgrow.core.weapon.Quality("common", 1.0, 1.0, 1.0);
        var masterwork = new com.devscafe.citymustgrow.core.weapon.Quality("masterwork", 1.2, 1.15, 1.3);
        var plain = Fletchery.combine(yew, silk, common);
        var fine = Fletchery.combine(yew, silk, masterwork);
        assertThat(fine.power()).isGreaterThan(plain.power());
        assertThat(fine.drawTicks()).isLessThan(plain.drawTicks());
        assertThat(fine.durability()).isGreaterThan(plain.durability());
    }

    @Test
    void theThreeStringsOfTheTableAreThere() {
        assertThat(Bowyer.DEFAULT.strings()).hasSize(3).extracting("id").containsExactly("plant_fiber", "sinew", "silk");
    }

    @Test
    void aStringWithNoPowerIsRefused() {
        assertThatThrownBy(() -> new BowString("frayed", 0, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aStringWithNoDurabilityIsRefused() {
        assertThatThrownBy(() -> new BowString("frayed", 1, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anArmingWithAnUnknownWoodStringOrQualityIsRefused() {
        var armoury = new com.devscafe.citymustgrow.core.weapon.Armoury(java.util.List.of(), java.util.List.of(), java.util.List.of(),
                java.util.List.of(new com.devscafe.citymustgrow.core.weapon.Quality("common", 1.0, 1.0, 1.0)));
        assertThat(new BowArming("driftwood", "plant_fiber", "common").problems(Bowyer.DEFAULT, armoury)).isNotEmpty();
        assertThat(new BowArming("ash", "cobweb", "common").problems(Bowyer.DEFAULT, armoury)).isNotEmpty();
        assertThat(new BowArming("ash", "plant_fiber", "divine").problems(Bowyer.DEFAULT, armoury)).isNotEmpty();
        assertThat(new BowArming("ash", "plant_fiber", "common").problems(Bowyer.DEFAULT, armoury)).isEmpty();
    }
}
