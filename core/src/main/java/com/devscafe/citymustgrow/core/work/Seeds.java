package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a village sows on its bare farmland (R1.11): the seed of the crop it holds least of, among
 * those it has a seed for in its stock. Wheat and beetroot are sown from their seeds, carrots and
 * potatoes from themselves (one is kept back for each, so the last carrot is never sown).
 */
public final class Seeds {

    /** A crop: what it yields and what it is sown from. */
    public record Crop(ResourceId produce, ResourceId seed) {
    }

    public static final List<Crop> VANILLA = List.of(
            new Crop(ResourceId.parse("wheat"), ResourceId.parse("wheat_seeds")),
            new Crop(ResourceId.parse("carrot"), ResourceId.parse("carrot")),
            new Crop(ResourceId.parse("potato"), ResourceId.parse("potato")),
            new Crop(ResourceId.parse("beetroot"), ResourceId.parse("beetroot_seeds")));

    /** Bread stands for wheat in the stock: three wheat make one. */
    private static final Map<ResourceId, ResourceId> FINISHED = Map.of(ResourceId.parse("wheat"), ResourceId.parse("bread"));

    private final Stockpile stock;
    private final List<Crop> crops;

    public Seeds(Stockpile stock, List<Crop> crops) {
        this.stock = stock;
        this.crops = List.copyOf(crops);
    }

    public static Seeds vanilla(Stockpile stock) {
        return new Seeds(stock, VANILLA);
    }

    /** The seed to sow next, taken from the stock; empty if the village has none to spare. */
    public Optional<ResourceId> take() {
        var pick = crops.stream()
                .filter(crop -> spare(crop) > 0)
                .min(Comparator.comparingLong(this::held).thenComparing(crop -> crop.produce()))
                .map(Crop::seed);
        pick.ifPresent(seed -> stock.withdrawUpTo(seed, 1));
        return pick;
    }

    /** Whether the village has any seed to spare (else no farmer walks to bare farmland). */
    public boolean any() {
        return crops.stream().anyMatch(crop -> spare(crop) > 0);
    }

    /** A seed that could not be sown goes back to the stock. */
    public void giveBack(ResourceId seed) {
        stock.deposit(seed, 1);
    }

    /** Seeds the village can sow of this crop: one kept back when the seed is the food itself. */
    private long spare(Crop crop) {
        long held = stock.amount(crop.seed());
        return crop.seed().equals(crop.produce()) ? held - 1 : held;
    }

    private long held(Crop crop) {
        long finished = Optional.ofNullable(FINISHED.get(crop.produce())).map(stock::amount).orElse(0L);
        return stock.amount(crop.produce()) + finished;
    }
}
