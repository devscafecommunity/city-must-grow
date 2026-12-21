package com.devscafe.citymustgrow.client.figure;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Who of a list is on the stage beside it (decision ui-kit §figuras): the one the player clicked,
 * known by who they are ({@code key}), not by their entry, so a list sent again keeps them; while
 * they are filtered out, or before any click, the first shown.
 */
public final class Picked<T> {

    private final Function<T, ?> key;
    private Object picked;

    public Picked(Function<T, ?> key) {
        this.key = key;
    }

    /** The player clicked {@code item}'s row. */
    public void pick(T item) {
        picked = key.apply(item);
    }

    /** Who is on the stage, of those {@code shown}; none when no one is shown. */
    public Optional<T> in(List<T> shown) {
        return shown.stream().filter(item -> Objects.equals(key.apply(item), picked)).findFirst()
                .or(() -> shown.stream().findFirst());
    }

    /** Whether {@code item} is the one on the stage, of those {@code shown}. */
    public boolean is(T item, List<T> shown) {
        return in(shown).map(on -> Objects.equals(key.apply(on), key.apply(item))).orElse(false);
    }
}
