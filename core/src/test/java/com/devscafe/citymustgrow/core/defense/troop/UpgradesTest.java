package com.devscafe.citymustgrow.core.defense.troop;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment.Price;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A kit paid with and without its weapon (decision forja-e-armas, section 7). */
class UpgradesTest {

    private static final ResourceId LEATHER = ResourceId.parse("minecraft:leather");

    private static Troop troop(String name, int tier, List<Price> cost) {
        return new Troop(ResourceId.parse("citymustgrow:troop/test/" + name), ResourceId.parse("citymustgrow:test"), tier,
                TroopLine.INFANTRY, false, List.of(), 0, cost);
    }

    @Test
    void a_kit_whose_weapon_the_armoury_gives_is_paid_without_the_weapons_iron() {
        var kit = List.of(new Price(Upgrades.IRON, 5), new Price(LEATHER, 2));
        assertThat(Upgrades.withoutWeapon(kit)).containsExactly(new Price(Upgrades.IRON, 5 - Upgrades.WEAPON_IRON), new Price(LEATHER, 2));
        // A kit that is the weapon and little else has no iron line left; one without iron is as it was.
        assertThat(Upgrades.withoutWeapon(List.of(new Price(Upgrades.IRON, 2), new Price(LEATHER, 1)))).containsExactly(new Price(LEATHER, 1));
        assertThat(Upgrades.withoutWeapon(List.of(new Price(Upgrades.IRON, 1)))).isEmpty();
        assertThat(Upgrades.withoutWeapon(List.of(new Price(LEATHER, 2)))).containsExactly(new Price(LEATHER, 2));
        // The weapon is one: two iron lines give up its iron once.
        assertThat(Upgrades.withoutWeapon(List.of(new Price(Upgrades.IRON, 1), new Price(Upgrades.IRON, 3))))
                .containsExactly(new Price(Upgrades.IRON, 2));
    }

    @Test
    void an_upgrade_says_what_was_paid_for_it() {
        var kit = List.of(new Price(Upgrades.IRON, 2), new Price(LEATHER, 1));
        var from = troop("militia", 2, List.of());
        var to = troop("spearman", 3, kit);
        assertThat(new Upgrades.Upgrade(from, to, 0).armed()).isFalse();
        assertThat(new Upgrades.Upgrade(from, to, 0).paid()).isEqualTo(kit);
        assertThat(new Upgrades.Upgrade(from, to, 0, true).paid()).containsExactly(new Price(LEATHER, 1));
    }
}
