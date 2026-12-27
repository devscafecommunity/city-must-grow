package com.devscafe.citymustgrow.core.bow;

import com.devscafe.citymustgrow.core.weapon.Armoury;
import java.util.List;
import java.util.Objects;

/**
 * What a persona's equipment asks for instead of an item, where a bow of the fletcher's would go
 * (decision {@code arco-e-flecheiro}, sections 7 and 8): a stave of {@code wood}, strung with
 * {@code string}, worked to {@code quality} — resolved to a real bow item when the soldier is
 * actually equipped (its loader's {@code BowItems} is bound by then), never at the persona file's
 * own parsing. Unlike a weapon's {@code Arming}, nothing here is picked by a soldier's own seed:
 * a bow has no parts to vary, the three names say the whole of it.
 */
public record BowArming(String wood, String string, String quality) {

    public BowArming {
        Objects.requireNonNull(wood, "wood");
        Objects.requireNonNull(string, "string");
        Objects.requireNonNull(quality, "quality");
    }

    /** Why {@code bowyer}/{@code armoury} cannot arm anyone with this; empty when all three are known. */
    public List<String> problems(Bowyer bowyer, Armoury armoury) {
        if (bowyer.wood(wood).isEmpty()) {
            return List.of("no bow wood " + wood);
        }
        if (bowyer.string(string).isEmpty()) {
            return List.of("no bow string " + string);
        }
        if (armoury.quality(quality).isEmpty()) {
            return List.of("no bow quality " + quality);
        }
        return List.of();
    }
}
