package com.devscafe.citymustgrow.core.arms;

import java.util.List;
import java.util.Objects;

/**
 * A shield's coat of arms (armas-e-maos: "suporte a brasões no escudo", one pattern/colour per
 * village or family): a vanilla banner pattern id and a vanilla dye colour name, picked
 * deterministically from an owner id (a village or family name) so the same owner always gets the
 * same crest, without java.util.Random (core stays deterministic).
 */
public record Crest(String pattern, String dyeColor) {

    /** The vanilla banner patterns used as crests, plain and legible at shield size. */
    private static final List<String> PATTERNS = List.of("border", "cross", "straight_cross", "bricks", "rhombus", "globe", "gradient");

    /** The vanilla dye colours used as crest fields, excluding white/black (too close to bare iron/wood). */
    private static final List<String> COLORS = List.of("red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple",
            "magenta", "pink", "brown");

    public Crest {
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(dyeColor, "dyeColor");
    }

    /** The crest for the given owner id (a village or family name): always the same for the same id. */
    public static Crest of(String ownerId) {
        Objects.requireNonNull(ownerId, "ownerId");
        int hash = fnv1a(ownerId);
        String pattern = PATTERNS.get(Math.floorMod(hash, PATTERNS.size()));
        String color = COLORS.get(Math.floorMod(hash / PATTERNS.size(), COLORS.size()));
        return new Crest(pattern, color);
    }

    /** FNV-1a over the id's characters: stable across JVMs, unlike String#hashCode's contract allows but never changes. */
    private static int fnv1a(String id) {
        int hash = 0x811c9dc5;
        for (int i = 0; i < id.length(); i++) {
            hash ^= id.charAt(i);
            hash *= 0x01000193;
        }
        return hash;
    }
}
