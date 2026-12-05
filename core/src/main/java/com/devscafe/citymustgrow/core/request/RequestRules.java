package com.devscafe.citymustgrow.core.request;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * What villagers make on request and under which limits, as data packs define it.
 *
 * @param professions    per profession, the things it makes
 * @param rare           the rare enchantments a request may add, Mending first
 * @param windowTops     per villager level (1 to 5), the most enchantment levels an item gets; clamped to vanilla's 19
 * @param premiumPermille the request price is at least this many thousandths of the vanilla route (never below 1000)
 * @param minFee         the fewest emeralds a request ever costs
 * @param workTicks      how long the villager takes before the item can be collected
 * @param limits         the queue and the weekly caps
 */
public record RequestRules(Map<ResourceId, List<RequestOption>> professions, List<RareEnchant> rare, List<Integer> windowTops,
                           int premiumPermille, long minFee, long workTicks, Limits limits) {

    /** The queue of a villager and the weekly caps, per villager and per player. */
    public record Limits(int queuePerVillager, int queuePerPlayer, int weeklyPerVillager, int weeklyPerPlayer) {

        public Limits {
            if (queuePerVillager < 1 || queuePerPlayer < 1 || weeklyPerVillager < 1 || weeklyPerPlayer < 1) {
                throw new IllegalArgumentException("limits must be at least 1");
            }
        }

        public static Limits defaults() {
            return new Limits(4, 2, 8, 6);
        }
    }

    /** The weakest premium: a request is never cheaper than the vanilla route. */
    public static final int WHOLE = 1000;
    public static final List<Integer> DEFAULT_WINDOW_TOPS = List.of(9, 12, 14, 17, 19);

    public RequestRules {
        var copy = new TreeMap<ResourceId, List<RequestOption>>();
        professions.forEach((profession, options) -> copy.put(profession, List.copyOf(options)));
        professions = Collections.unmodifiableMap(copy);
        rare = List.copyOf(rare);
        if (windowTops.size() != RequestOption.MAX_LEVEL) {
            throw new IllegalArgumentException("window_tops needs one entry per villager level (" + RequestOption.MAX_LEVEL + ")");
        }
        windowTops = windowTops.stream()
                .map(top -> Math.clamp(top, Quality.VANILLA_MIN, Quality.VANILLA_MAX))
                .toList();
        premiumPermille = Math.max(WHOLE, premiumPermille);
        if (minFee < 1 || minFee > 64 || workTicks < 0 || workTicks > 24_000 * 7L) {
            throw new IllegalArgumentException("min_fee must be within 1..64 and work_ticks within 0..168000");
        }
    }

    /** Nothing on offer, the shipped numbers. */
    public static RequestRules defaults() {
        return new RequestRules(Map.of(), List.of(), DEFAULT_WINDOW_TOPS, 1100, 1, 300, Limits.defaults());
    }

    /** The enchantment levels a villager of this level may give: vanilla's lowest up to the top of its window. */
    public Quality.Range window(int villagerLevel) {
        int level = Math.clamp(villagerLevel, 1, RequestOption.MAX_LEVEL);
        return new Quality.Range(Quality.VANILLA_MIN, windowTops.get(level - 1));
    }

    /** What a profession makes, whatever the villager level. */
    public List<RequestOption> options(ResourceId profession) {
        return professions.getOrDefault(profession, List.of());
    }

    public Optional<RequestOption> option(ResourceId profession, ResourceId item) {
        return options(profession).stream().filter(option -> option.item().equals(item)).findFirst();
    }

    public Optional<RareEnchant> rareEnchant(ResourceId enchantment) {
        return rare.stream().filter(entry -> entry.enchantment().equals(enchantment)).findFirst();
    }
}
