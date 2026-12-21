package com.devscafe.citymustgrow.core.arms;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashSet;
import org.junit.jupiter.api.Test;

/** The weapons of decision armas-e-maos §2. */
class ArmouryTest {

    private static Weapon weapon(String id) {
        return Armoury.DEFAULT.find(id).orElseThrow();
    }

    @Test
    void theArmingSwordIsTheIronSwordsYardstick() {
        var sword = weapon("arming_sword");
        assertThat(sword.damage()).isEqualTo(6f);
        assertThat(sword.speed()).isEqualTo(1.6f);
        assertThat(sword.damageModifier()).isEqualTo(5f);
        assertThat(sword.speedModifier()).isEqualTo(-2.4f, org.assertj.core.data.Offset.offset(1e-6f));
        assertThat(sword.proficiency()).isEqualTo(Proficiency.ONE_HANDED);
        assertThat(sword.grip()).isEqualTo(Grip.ONE_HAND);
    }

    @Test
    void fourteenWeaponsOfEverySort() {
        assertThat(Armoury.DEFAULT.weapons()).hasSize(14);
        var ids = new LinkedHashSet<String>();
        Armoury.DEFAULT.weapons().forEach(each -> assertThat(ids.add(each.id())).as("unique %s", each.id()).isTrue());
        for (var proficiency : new Proficiency[] {Proficiency.ONE_HANDED, Proficiency.TWO_HANDED, Proficiency.POLEARM,
                Proficiency.SHIELD, Proficiency.BOW, Proficiency.THROWING}) {
            assertThat(Armoury.DEFAULT.weapons()).as("%s", proficiency).anyMatch(each -> each.proficiency() == proficiency);
        }
    }

    @Test
    void lighterIsFasterAndWeakerAmongTheMeleeWeapons() {
        assertThat(weapon("dagger").speed()).isGreaterThan(weapon("short_sword").speed());
        assertThat(weapon("short_sword").speed()).isGreaterThan(weapon("arming_sword").speed());
        assertThat(weapon("arming_sword").speed()).isGreaterThan(weapon("longsword").speed());
        assertThat(weapon("longsword").speed()).isGreaterThan(weapon("war_hammer").speed());
        assertThat(weapon("dagger").damage()).isLessThan(weapon("arming_sword").damage());
        assertThat(weapon("war_hammer").damage()).isGreaterThan(weapon("longsword").damage());
    }

    @Test
    void polearmsReachFartherAndThePikeCannotStrikeClose() {
        assertThat(weapon("pike").reach()).isEqualTo(5f);
        assertThat(weapon("pike").minReach()).isEqualTo(2f);
        assertThat(weapon("halberd").reach()).isEqualTo(4f);
        assertThat(weapon("dagger").reach()).isLessThan(Weapon.HAND_REACH);
        assertThat(weapon("arming_sword").reachesLikeAHand()).isTrue();
        assertThat(weapon("pike").reachesLikeAHand()).isFalse();
    }

    @Test
    void twoHandedWeaponsAreTheHeavyOnes() {
        assertThat(Armoury.DEFAULT.weapons().stream().filter(each -> each.grip() == Grip.TWO_HANDS).map(Weapon::id))
                .containsExactlyInAnyOrder("longsword", "war_hammer", "halberd", "pike");
    }

    @Test
    void shieldsTradeSpeedForCover() {
        var round = weapon("round_shield").shield().orElseThrow();
        var heater = weapon("heater_shield").shield().orElseThrow();
        var tower = weapon("tower_shield").shield().orElseThrow();
        assertThat(round.delay()).isLessThan(heater.delay());
        assertThat(heater.delay()).isLessThan(tower.delay());
        assertThat(round.angle()).isLessThan(tower.angle());
        assertThat(round.blocked()).isLessThan(1f);
        assertThat(heater.blocked()).isEqualTo(1f);
        assertThat(tower.armor()).isEqualTo(2);
        assertThat(tower.speedPercent()).isEqualTo(-10);
        assertThat(weapon("arming_sword").shield()).isEmpty();
    }

    @Test
    void heavyWeaponsAndBigShieldsLastLongerAndAThrowHasNoWear() {
        assertThat(weapon("arming_sword").durability()).isEqualTo(250);
        assertThat(weapon("war_hammer").durability()).isEqualTo(375);
        assertThat(weapon("tower_shield").durability()).isGreaterThan(weapon("round_shield").durability());
        assertThat(weapon("longbow").durability()).isEqualTo(384);
        assertThat(weapon("javelin").durability()).isZero();
    }

    @Test
    void heavyHeadsKnockAShieldDown() {
        assertThat(weapon("war_hammer").disablesShield()).isEqualTo(5f);
        assertThat(weapon("flanged_mace").disablesShield()).isEqualTo(1.5f);
        assertThat(weapon("dagger").disablesShield()).isZero();
    }

    @Test
    void anUnknownWeaponIsNone() {
        assertThat(Armoury.DEFAULT.find("excalibur")).isEmpty();
    }
}
