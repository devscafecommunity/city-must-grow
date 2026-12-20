package com.devscafe.citymustgrow.core.arms;

import java.util.List;
import java.util.Optional;

/** The mod's weapons (decision armas-e-maos §2), iron all: the table the items are made from. */
public record Armoury(List<Weapon> weapons) {

    public static final Armoury DEFAULT = new Armoury(List.of(
            Weapon.melee("dagger", Proficiency.ONE_HANDED, Grip.ONE_HAND, 4, 2.0f, 2.5f, 0, true, 0),
            Weapon.melee("short_sword", Proficiency.ONE_HANDED, Grip.ONE_HAND, 5, 1.8f, 3, 0, false, 0),
            Weapon.melee("arming_sword", Proficiency.ONE_HANDED, Grip.ONE_HAND, 6, 1.6f, 3, 0, false, 0),
            Weapon.melee("flanged_mace", Proficiency.ONE_HANDED, Grip.ONE_HAND, 7, 1.1f, 3, 0, false, 1.5f),
            Weapon.melee("longsword", Proficiency.TWO_HANDED, Grip.TWO_HANDS, 8, 1.3f, 3.5f, 0, false, 0),
            Weapon.melee("war_hammer", Proficiency.TWO_HANDED, Grip.TWO_HANDS, 10, 0.9f, 3, 0, false, 5),
            Weapon.melee("halberd", Proficiency.POLEARM, Grip.TWO_HANDS, 9, 1.0f, 4, 1, false, 3),
            Weapon.melee("pike", Proficiency.POLEARM, Grip.TWO_HANDS, 7, 0.9f, 5, 2, true, 0),
            Weapon.shield("round_shield", new Weapon.Shield(0.10f, 70, 0.8f, 0, 0, 250)),
            Weapon.shield("heater_shield", new Weapon.Shield(0.25f, 90, 1f, 0, 0, 336)),
            Weapon.shield("kite_shield", new Weapon.Shield(0.30f, 100, 1f, 1, 0, 400)),
            Weapon.shield("tower_shield", new Weapon.Shield(0.40f, 135, 1f, 2, -10, 500)),
            Weapon.ranged("longbow", Proficiency.BOW, 0),
            Weapon.ranged("javelin", Proficiency.THROWING, 6)));

    public Armoury {
        weapons = List.copyOf(weapons);
    }

    public Optional<Weapon> find(String id) {
        return weapons.stream().filter(weapon -> weapon.id().equals(id)).findFirst();
    }
}
