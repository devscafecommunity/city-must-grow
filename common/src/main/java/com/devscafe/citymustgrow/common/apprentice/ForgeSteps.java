package com.devscafe.citymustgrow.common.apprentice;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The names the apprenticeships know the forge's steps by, from the words the stations answer with
 * ({@code Stations.Step#message} without its prefix): {@code bloomery.lit} and {@code forge.lit}
 * are both {@code light}. Plain text, no game class, so tests read it without the game.
 */
public final class ForgeSteps {

    private static final Map<String, String> BY_WORD = byWord();
    /** Every step a path may name. */
    public static final List<String> KNOWN = List.of("load", "light", "pump", "collect", "stoke", "place", "weld", "take",
            "template", "blow", "cold_blow", "forged", "shattered", "fill", "quench", "grind", "assemble", "burnt");

    private ForgeSteps() {
    }

    private static Map<String, String> byWord() {
        var steps = new TreeMap<String, String>();
        steps.put("loaded", "load");
        steps.put("lit", "light");
        steps.put("pumped", "pump");
        steps.put("collected", "collect");
        steps.put("stoked", "stoke");
        steps.put("stoked_unlit", "stoke");
        steps.put("placed", "place");
        steps.put("placed_unlit", "place");
        steps.put("placed_cold", "place");
        steps.put("welded", "weld");
        steps.put("filled", "fill");
        steps.put("assembled", "assemble");
        return steps;
    }

    /** The step a station's answer {@code message} (without {@code citymustgrow.forge.}) was. */
    public static String step(String message) {
        int dot = message.indexOf('.');
        String place = dot < 0 ? "" : message.substring(0, dot);
        String word = message.substring(dot + 1);
        if (place.equals("taken")) {
            return "take";
        }
        if (place.equals("tub") && List.of("right", "too_hot", "too_cold", "cracked").contains(word)) {
            return "quench";
        }
        if (place.equals("grind") && List.of("keen", "dull", "thin").contains(word)) {
            return "grind";
        }
        return BY_WORD.getOrDefault(word, word);
    }
}
