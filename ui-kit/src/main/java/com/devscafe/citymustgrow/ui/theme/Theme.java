package com.devscafe.citymustgrow.ui.theme;

import com.devscafe.citymustgrow.ui.layout.Insets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.Identifier;

/**
 * The look every screen of the kit shares: the colour of each {@link Tone}, the spacing steps, the
 * sprite of each {@link Frame} and the room each frame keeps inside its border. Change a theme and
 * every screen changes with it; a screen never says a colour or a pixel of padding of its own.
 *
 * @param namespace  where the sprites are ({@code <namespace>:kit/<frame>})
 * @param tones      the colour of each tone, ARGB
 * @param shadowed   tones drawn with a shadow (light text on wood); on parchment ink has none
 * @param frames     the room each frame keeps inside its border
 * @param hover      laid over a row the pointer is on, ARGB
 * @param selection  laid over a selected row, ARGB
 * @param rule       a rule between rows or sections, ARGB
 * @param dim        laid over the world behind a screen, ARGB
 */
public record Theme(String name, String namespace, Map<Tone, Integer> tones, java.util.Set<Tone> shadowed,
                    Map<Frame, Insets> frames, Spacing spacing, int hover, int selection, int rule, int dim) {

    /** The steps of space between and inside things, smallest first. */
    public record Spacing(int tight, int small, int medium, int large) {
    }

    public Theme {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(namespace, "namespace");
        tones = Map.copyOf(new EnumMap<>(tones));
        for (var tone : Tone.values()) {
            if (!tones.containsKey(tone)) {
                throw new IllegalArgumentException(name + " has no colour for " + tone);
            }
        }
        shadowed = java.util.Set.copyOf(shadowed);
        frames = Map.copyOf(new EnumMap<>(frames));
        Objects.requireNonNull(spacing, "spacing");
    }

    public int color(Tone tone) {
        return tones.get(tone);
    }

    public boolean shadow(Tone tone) {
        return shadowed.contains(tone);
    }

    /** The room the frame keeps inside its border, for what is laid in it. */
    public Insets inside(Frame frame) {
        return frames.getOrDefault(frame, Insets.NONE);
    }

    public Identifier sprite(Frame frame) {
        return Identifier.fromNamespaceAndPath(namespace, "kit/" + frame.sprite());
    }
}
