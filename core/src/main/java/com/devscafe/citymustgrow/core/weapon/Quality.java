package com.devscafe.citymustgrow.core.weapon;

/** How well it was made, from rusty to masterwork: what it does to damage, speed and uses. */
public record Quality(String id, double damage, double speed, double durability) {
}
