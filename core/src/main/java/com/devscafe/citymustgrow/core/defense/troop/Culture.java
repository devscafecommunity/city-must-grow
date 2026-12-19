package com.devscafe.citymustgrow.core.defense.troop;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A military culture ({@code data/<ns>/citymustgrow/culture/<name>.json}): the villages of its
 * landscapes raise its troops (decision {@code arvores-de-tropas} §2).
 *
 * @param id         {@code citymustgrow:desert}
 * @param landscapes the landscapes whose villages are of this culture
 * @param recruit    the troop a newly enlisted villager becomes (tier 1)
 * @param founding   the founding garrison, in order (it is fielded above the recruits' tier so a new
 *                   village is not defenceless); taken round when the garrison is bigger
 * @param signature  its signature troop, for the doc and the panel
 * @param mix        how it likes its garrison, by line (weights): a soldier is upgraded into the line
 *                   the garrison lacks most against these weights, unless the player chose
 * @param aliases    older persona ids that are troops of this culture (old saves: {@code citymustgrow:guard})
 * @param primary    heraldic colours (RGB): the tabard
 * @param secondary  trim and insignia (RGB)
 */
public record Culture(ResourceId id, List<Landscape> landscapes, ResourceId recruit, List<ResourceId> founding,
                      ResourceId signature, Map<TroopLine, Integer> mix, Map<ResourceId, ResourceId> aliases,
                      int primary, int secondary) {

    public Culture {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(recruit, "recruit");
        Objects.requireNonNull(signature, "signature");
        landscapes = List.copyOf(landscapes);
        founding = List.copyOf(founding);
        mix = Map.copyOf(mix);
        aliases = java.util.Collections.unmodifiableMap(new TreeMap<>(aliases));
        if (founding.isEmpty()) {
            throw new IllegalArgumentException("a culture needs a founding garrison: " + id);
        }
    }

    /** The weight of {@code line} in its garrison: 1 for a line it says nothing of. */
    public int weight(TroopLine line) {
        return Math.max(1, mix.getOrDefault(line, 1));
    }

    /** The troop of its founding garrison for the {@code index}th guard. */
    public ResourceId founding(int index) {
        return founding.get(Math.floorMod(index, founding.size()));
    }
}
