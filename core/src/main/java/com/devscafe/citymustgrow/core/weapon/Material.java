package com.devscafe.citymustgrow.core.weapon;

/**
 * What the metal parts are made of.
 *
 * @param hardness   what it does to damage (an edge that holds)
 * @param massFactor its density against iron's
 * @param durability what it does to the uses
 * @param tint       the colour of its metal, 0xRRGGBB
 */
public record Material(String id, double hardness, double massFactor, double durability, int tint) {
}
