package com.devscafe.citymustgrow.core.weapon;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The rules of weapons by parts (decision forja-e-armas, section 2). */
class ArmouryTest {

    private static Part part(String id, Slot slot, List<String> families, List<String> tags, List<String> requires, int mass,
                             int length, DamageKind damage) {
        return new Part(id, slot, families, tags, requires, mass, length, Optional.ofNullable(damage), 1.0, 1.0);
    }

    private static final List<Slot> ALL = List.of(Slot.HEAD, Slot.GUARD, Slot.GRIP, Slot.POMMEL);
    private static final Armoury ARMOURY = new Armoury(
            List.of(new Family("sword", ALL, Hold.ONE_HAND, 900, 1300, 6.0, 1.6, 400, 12, 0.03, 0, true, "sword"),
                    new Family("axe", List.of(Slot.HEAD, Slot.GRIP), Hold.TWO_HAND, 1400, 3000, 10, 0.8, 400, 55, 0.008, 0.3,
                            false, "pole"),
                    new Family("spear", List.of(Slot.HEAD, Slot.GRIP), Hold.POLE, 1000, 2200, 6.5, 1.2, 300, 45, 0.01, 0.4,
                            true, "pole")),
            List.of(part("blade", Slot.HEAD, List.of("sword"), List.of("blade"), List.of(), 660, 81, DamageKind.CUT),
                    part("estoc", Slot.HEAD, List.of("sword"), List.of("blade"), List.of(), 640, 79, DamageKind.PIERCE),
                    part("slab", Slot.HEAD, List.of("sword"), List.of("blade"), List.of(), 1400, 90, DamageKind.CUT),
                    part("cross", Slot.GUARD, List.of("sword"), List.of(), List.of(), 130, 18, null),
                    part("grip", Slot.GRIP, List.of("sword"), List.of(), List.of(), 70, 10, null),
                    part("light_pommel", Slot.POMMEL, List.of("sword"), List.of(), List.of(), 120, 4, null),
                    part("heavy_pommel", Slot.POMMEL, List.of("sword"), List.of(), List.of(), 300, 5, null),
                    part("dane", Slot.HEAD, List.of("axe"), List.of("axe", "heavy_head"), List.of("two_hand_shaft"), 850, 24,
                            DamageKind.CUT),
                    part("long_haft", Slot.GRIP, List.of("axe"), List.of("two_hand_shaft"), List.of(), 900, 140, null),
                    part("stick", Slot.GRIP, List.of("axe"), List.of(), List.of(), 700, 100, null),
                    part("leaf", Slot.HEAD, List.of("spear"), List.of(), List.of(), 320, 30, DamageKind.PIERCE),
                    part("shaft", Slot.GRIP, List.of("spear"), List.of(), List.of(), 1000, 190, null)),
            List.of(new Material("iron", 0.93, 1.0, 0.8, 0xAAAAAA), new Material("steel", 1.0, 0.99, 1.0, 0xDDDDDD),
                    new Material("bronze", 0.88, 1.12, 0.7, 0xC98F45)),
            List.of(new Quality("common", 1, 1, 1), new Quality("masterwork", 1.12, 1.08, 1.6)));

    private static WeaponRecipe sword(String blade, String pommel) {
        return WeaponRecipe.of("sword", blade, "cross", "grip", pommel, "steel", "common", "", 0);
    }

    @Test
    void a_sword_of_plain_parts_is_a_weapon_with_its_mass_and_kind_of_hit() {
        var stats = ARMOURY.stats(sword("blade", "light_pommel")).orElseThrow();

        assertThat(stats.massGrams()).isEqualTo((int) Math.round((660 + 130 + 120) * 0.99 + 70));
        assertThat(stats.lengthCm()).isEqualTo(81 + 10 + 4);
        assertThat(stats.damage()).isEqualTo(DamageKind.CUT);
        assertThat(stats.hold()).isEqualTo(Hold.ONE_HAND);
        assertThat(stats.durability()).isEqualTo(400);
        assertThat(ARMOURY.stats(sword("estoc", "light_pommel")).orElseThrow().damage()).isEqualTo(DamageKind.PIERCE);
    }

    @Test
    void a_heavier_pommel_brings_the_balance_in_and_makes_the_sword_faster() {
        var light = ARMOURY.stats(sword("blade", "light_pommel")).orElseThrow();
        var heavy = ARMOURY.stats(sword("blade", "heavy_pommel")).orElseThrow();

        assertThat(heavy.balanceCm()).isLessThan(light.balanceCm());
        assertThat(heavy.attackSpeed()).isGreaterThan(light.attackSpeed());
        assertThat(heavy.massGrams()).isGreaterThan(light.massGrams());
        // The weight forward is what a cut lands with.
        assertThat(heavy.attackDamage()).isLessThan(light.attackDamage());
    }

    @Test
    void what_falls_outside_the_familys_historical_mass_is_refused_and_says_why() {
        var refusals = ARMOURY.refusals(sword("slab", "heavy_pommel"));

        assertThat(refusals).extracting(Refusal::reason).containsExactly(Refusal.Reason.TOO_HEAVY);
        assertThat(refusals.get(0).detail()).contains("1300 g");
        assertThat(ARMOURY.stats(sword("slab", "heavy_pommel"))).isEmpty();
    }

    @Test
    void the_material_weighs_on_the_metal_parts_only() {
        var steel = ARMOURY.stats(sword("blade", "light_pommel")).orElseThrow();
        var bronze = ARMOURY.stats(WeaponRecipe.of("sword", "blade", "cross", "grip", "light_pommel", "bronze", "common", "", 0))
                .orElseThrow();

        assertThat(bronze.massGrams()).isEqualTo((int) Math.round((660 + 130 + 120) * 1.12 + 70));
        assertThat(bronze.attackDamage()).isLessThan(steel.attackDamage());
        assertThat(bronze.durability()).isLessThan(steel.durability());
    }

    @Test
    void parts_fit_by_family_slot_and_tags() {
        var heavyHeadOnAStick = WeaponRecipe.of("axe", "dane", "", "stick", "", "steel", "common", "", 0);
        var bladeOnAShaft = WeaponRecipe.of("spear", "blade", "", "shaft", "", "steel", "common", "", 0);
        var guardOnAnAxe = WeaponRecipe.of("axe", "dane", "cross", "long_haft", "", "steel", "common", "", 0);
        var noPommel = WeaponRecipe.of("sword", "blade", "cross", "grip", "", "steel", "common", "", 0);
        var pommelAsBlade = WeaponRecipe.of("sword", "heavy_pommel", "cross", "grip", "light_pommel", "steel", "common", "", 0);

        assertThat(ARMOURY.valid(WeaponRecipe.of("axe", "dane", "", "long_haft", "", "steel", "common", "", 0))).isTrue();
        assertThat(ARMOURY.refusals(heavyHeadOnAStick)).extracting(Refusal::reason).contains(Refusal.Reason.MISSING_TAG);
        assertThat(ARMOURY.refusals(heavyHeadOnAStick).get(0).detail()).contains("two_hand_shaft");
        assertThat(ARMOURY.refusals(bladeOnAShaft)).extracting(Refusal::reason).containsExactly(Refusal.Reason.PART_NOT_FOR_FAMILY);
        assertThat(ARMOURY.refusals(guardOnAnAxe)).extracting(Refusal::reason).containsExactly(Refusal.Reason.SLOT_NOT_IN_FAMILY);
        assertThat(ARMOURY.refusals(noPommel)).extracting(Refusal::reason).containsExactly(Refusal.Reason.MISSING_PART);
        assertThat(ARMOURY.refusals(pommelAsBlade)).extracting(Refusal::reason).containsExactly(Refusal.Reason.WRONG_SLOT);
    }

    @Test
    void unknown_names_are_refused_by_name() {
        var recipe = WeaponRecipe.of("lightsaber", "blade", "cross", "grip", "light_pommel", "mithril", "legendary", "", 0);

        assertThat(ARMOURY.refusals(recipe)).extracting(Refusal::reason).containsExactly(Refusal.Reason.UNKNOWN_FAMILY,
                Refusal.Reason.UNKNOWN_MATERIAL, Refusal.Reason.UNKNOWN_QUALITY);
        assertThat(ARMOURY.refusals(sword("excalibur", "light_pommel"))).extracting(Refusal::reason)
                .containsExactly(Refusal.Reason.UNKNOWN_PART);
    }

    @Test
    void the_makers_hand_moves_length_and_mass_a_little_and_always_the_same() {
        var plain = ARMOURY.stats(sword("blade", "light_pommel")).orElseThrow();
        int different = 0;
        for (long seed = 1; seed <= 200; seed++) {
            var recipe = sword("blade", "light_pommel").withVariation(seed);
            var made = ARMOURY.stats(recipe).orElseThrow();
            assertThat(made).isEqualTo(ARMOURY.stats(recipe).orElseThrow());
            assertThat(made.lengthCm()).isBetween((int) Math.floor(14 + 81 * 0.925), (int) Math.ceil(14 + 81 * 1.075));
            assertThat((double) made.massGrams()).isBetween(plain.massGrams() - 660 * 0.08, plain.massGrams() + 660 * 0.08);
            if (!made.equals(plain)) {
                different++;
            }
        }
        assertThat(different).isGreaterThan(190);
        assertThat(Armoury.sway(0, 1)).isEqualTo(1.0);
    }

    @Test
    void quality_changes_damage_speed_and_uses() {
        var common = ARMOURY.stats(sword("blade", "light_pommel")).orElseThrow();
        var master = ARMOURY.stats(WeaponRecipe.of("sword", "blade", "cross", "grip", "light_pommel", "steel", "masterwork", "", 0))
                .orElseThrow();

        assertThat(master.attackDamage()).isGreaterThan(common.attackDamage());
        assertThat(master.attackSpeed()).isGreaterThan(common.attackSpeed());
        assertThat(master.durability()).isEqualTo(640);
    }

    @Test
    void a_long_weapon_reaches_further_and_a_spears_head_lengthens_it() {
        var spear = ARMOURY.stats(WeaponRecipe.of("spear", "leaf", "", "shaft", "", "steel", "common", "", 0)).orElseThrow();
        var axe = ARMOURY.stats(WeaponRecipe.of("axe", "dane", "", "long_haft", "", "steel", "common", "", 0)).orElseThrow();
        var sword = ARMOURY.stats(sword("blade", "light_pommel")).orElseThrow();

        assertThat(spear.lengthCm()).isEqualTo(220);
        assertThat(axe.lengthCm()).isEqualTo(140);
        assertThat(spear.reach()).isEqualTo(1.25);
        assertThat(sword.reach()).isEqualTo(0.0);
        assertThat(spear.reach()).isGreaterThan(axe.reach());
        assertThat(axe.balanceCm()).isGreaterThan(sword.balanceCm());
    }

    @Test
    void the_combinations_of_a_family_are_the_valid_ones_in_a_fixed_order() {
        var swords = ARMOURY.combinations("sword", "steel", "common");

        assertThat(swords).hasSize(4).allMatch(ARMOURY::valid);
        assertThat(swords).isEqualTo(ARMOURY.combinations("sword", "steel", "common"));
        assertThat(ARMOURY.combinations("axe", "steel", "common")).hasSize(1);
        assertThat(ARMOURY.sample("sword", "steel", "common", 5)).contains(swords.get(1));
        assertThat(ARMOURY.sample("nothing", "steel", "common", 0)).isEmpty();
        assertThat(ARMOURY.tags(swords.get(0))).containsExactly("blade");
    }
}
