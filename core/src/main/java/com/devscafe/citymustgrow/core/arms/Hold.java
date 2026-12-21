package com.devscafe.citymustgrow.core.arms;

import java.util.Objects;
import java.util.Optional;

/** What one hand holds: the proficiency it drills (none for an empty hand or a plain item) and its grip. */
public record Hold(Optional<Proficiency> proficiency, Grip grip) {

    public static final Hold EMPTY = new Hold(Optional.empty(), Grip.EMPTY);
    public static final Hold ITEM = new Hold(Optional.empty(), Grip.ITEM);

    public Hold {
        Objects.requireNonNull(proficiency, "proficiency");
        Objects.requireNonNull(grip, "grip");
    }

    /** A weapon of {@code proficiency} held by {@code grip}. */
    public static Hold of(Proficiency proficiency, Grip grip) {
        return new Hold(Optional.of(proficiency), grip);
    }
}
