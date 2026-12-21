package com.devscafe.citymustgrow.core.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devscafe.citymustgrow.core.weapon.Forging.Quench;
import com.devscafe.citymustgrow.core.weapon.Forging.Work;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ForgingTest {

    private static final Forging RULES = Forging.DEFAULTS;
    private static final Material POOR = new Material("poor_iron", 0.85, 1, 1, 0);
    private static final Material STEEL = new Material("tempered_steel", 1.1, 1, 1, 0);

    private static Part part(String id, Slot slot, int mass, DamageKind kind) {
        return new Part(id, slot, List.of("sword"), List.of(), List.of(), mass, 10, Optional.ofNullable(kind), 1, 1);
    }

    @Test
    void metalCoolsATickAtATimeAndAForgeHeatsItFaster() {
        long now = 1000;
        long coldAt = Heat.coldAt(800, now);
        assertEquals(800, Heat.temperature(coldAt, now));
        assertEquals(800 - 100 * Heat.COOLING, Heat.temperature(coldAt, now + 100));
        assertEquals(0, Heat.temperature(coldAt, now + 5000));
        long heated = coldAt;
        for (int tick = 0; tick < 10; tick++) {
            heated = Heat.heated(heated, now + tick);
        }
        assertEquals(800 + 10 * Heat.HEATING, Heat.temperature(heated, now + 10));
    }

    @Test
    void heatNeverPassesTheForgesAndReadsAsBands() {
        long coldAt = 0;
        for (int tick = 0; tick < 2000; tick++) {
            coldAt = Heat.heated(coldAt, tick);
        }
        assertEquals(Heat.MAX, Heat.temperature(coldAt, 1999));
        assertEquals(Heat.Band.COLD, Heat.band(0));
        assertEquals(Heat.Band.WARM, Heat.band(Heat.WARM_FROM));
        assertEquals(Heat.Band.RED, Heat.band(Heat.RED_FROM));
        assertEquals(Heat.Band.WHITE, Heat.band(Heat.WHITE_FROM));
        assertTrue(Heat.Band.RED.workable());
        assertFalse(Heat.Band.WARM.workable());
    }

    @Test
    void aPartNeedsBlowsAndMetalByItsMass() {
        var blade = part("blade", Slot.HEAD, 660, DamageKind.CUT);
        var need = RULES.need(blade).orElseThrow();
        assertEquals(12, need.blows());
        assertEquals(2, need.metal());
        assertEquals(new Forging.Need(4, 1), RULES.need(part("guard", Slot.GUARD, 130, null)).orElseThrow());
        assertTrue(RULES.need(part("grip", Slot.GRIP, 90, null)).isEmpty(), "wood is not forged");
        assertThrows(IllegalArgumentException.class, () -> new Forging.Need(0, 1));
    }

    @Test
    void anOverrideSaysAPartsNeedOutright() {
        var rules = new Forging(450, 55, 4, 16, Map.of("blade", new Forging.Need(7, 3)), Map.of("minecraft:iron_ingot", "wrought_iron"), 6, 10);
        assertEquals(new Forging.Need(7, 3), rules.need(part("blade", Slot.HEAD, 660, DamageKind.CUT)).orElseThrow());
        assertEquals(Optional.of("wrought_iron"), rules.material("minecraft:iron_ingot"));
        assertTrue(rules.material("minecraft:dirt").isEmpty());
    }

    @Test
    void theAnvilOffersOnlyWhatTheMetalIsEnoughFor() {
        var armoury = new Armoury(List.of(), List.of(part("blade", Slot.HEAD, 660, DamageKind.CUT),
                part("guard", Slot.GUARD, 130, null), part("grip", Slot.GRIP, 90, null)), List.of(), List.of());
        assertEquals(List.of("guard"), RULES.templates(armoury, 1).stream().map(Part::id).toList());
        assertEquals(2, RULES.templates(armoury, 2).size());
    }

    @Test
    void aPerfectProcessOnTheBestSteelIsAMasterworkAndOnPoorIronStillGood() {
        var perfect = new Work(12, 0, Quench.RIGHT, 8);
        assertEquals("masterwork", RULES.quality(perfect, STEEL, true));
        assertEquals(1.0, RULES.score(perfect, STEEL, true), 1e-9);
        assertEquals(Forging.PROCESS_SHARE, RULES.score(perfect, POOR, true), 1e-9, "the process is two thirds");
        assertEquals("balanced", RULES.quality(perfect, POOR, true));
    }

    @Test
    void coldBlowsAndBadQuenchesCostQuality() {
        assertEquals("cracked", RULES.quality(new Work(8, 4, Quench.RIGHT, 8), STEEL, true), "four flaws crack it");
        assertEquals("cracked", RULES.quality(new Work(11, 1, Quench.TOO_HOT, 8), STEEL, true), "a flawed piece cracks in a white-hot quench");
        assertEquals("balanced", RULES.quality(new Work(12, 0, Quench.NONE, 8), STEEL, true), "unhardened is at best balanced");
        var soft = RULES.quality(new Work(12, 0, Quench.TOO_COLD, 8), STEEL, true);
        assertEquals("balanced", soft);
        assertTrue(RULES.score(new Work(12, 0, Quench.RIGHT, 8), STEEL, true) > RULES.score(new Work(10, 2, Quench.RIGHT, 8), STEEL, true));
        assertEquals("common", RULES.quality(new Work(10, 2, Quench.TOO_COLD, 6), POOR, true));
    }

    @Test
    void theGrindstoneHasASweetSpot() {
        assertEquals(Forging.Edge.DULL, RULES.edge(0));
        assertEquals(Forging.Edge.KEEN, RULES.edge(6));
        assertEquals(Forging.Edge.KEEN, RULES.edge(10));
        assertEquals(Forging.Edge.THIN, RULES.edge(11));
        double keen = RULES.process(new Work(12, 0, Quench.RIGHT, 8), true);
        assertTrue(keen > RULES.process(new Work(12, 0, Quench.RIGHT, 3), true));
        assertTrue(keen > RULES.process(new Work(12, 0, Quench.RIGHT, 20), true));
        assertEquals(1.0, RULES.process(new Work(4, 0, Quench.RIGHT, 0), false), 1e-9, "a guard takes no edge");
        assertTrue(Forging.edged(part("blade", Slot.HEAD, 660, DamageKind.CUT)));
        assertFalse(Forging.edged(part("mace", Slot.HEAD, 660, DamageKind.BLUNT)));
    }

    @Test
    void theHeadWeighsMostInTheAssembledWeapon() {
        var parts = new EnumMap<Slot, String>(Slot.class);
        parts.put(Slot.HEAD, "masterwork");
        parts.put(Slot.GUARD, "common");
        parts.put(Slot.GRIP, "common");
        parts.put(Slot.POMMEL, "common");
        assertEquals("balanced", Forging.assembled(parts));
        parts.put(Slot.GUARD, "masterwork");
        parts.put(Slot.POMMEL, "masterwork");
        assertEquals("tempered", Forging.assembled(parts));
        parts.put(Slot.HEAD, "cracked");
        assertEquals("cracked", Forging.assembled(parts));
        assertEquals("common", Forging.assembled(Map.of()));
    }

    @Test
    void aFamilyWithASlotNobodyCanMakeIsReported() {
        var family = new Family("sword", List.of(Slot.HEAD, Slot.GRIP), Hold.ONE_HAND, 100, 5000, 5, 1.6, 100, 0, 0, 0, true, "sword");
        var armoury = new Armoury(List.of(family), List.of(part("blade", Slot.HEAD, 660, DamageKind.CUT),
                part("grip", Slot.GRIP, 90, null)), List.of(), List.of());
        assertEquals(List.of("sword/grip"), RULES.unobtainable(armoury, List.of()));
        assertEquals(List.of(), RULES.unobtainable(armoury, List.of("grip")));
    }
}
