package com.devscafe.citymustgrow.core.weapon;

/** The three kinds of hit, after Mount and Blade: what armour does to each differs. */
public enum DamageKind {
    CUT, PIERCE, BLUNT;

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
