package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.PriceCurve;
import com.devscafe.citymustgrow.core.trade.PriceList;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

/**
 * Market prices from data packs: {@code data/<ns>/citymustgrow/price/*.json}, read like the rest of
 * the content (vanilla logs and skips files that do not parse). Files merge in id order, so a later
 * file overrides an item's price from an earlier one.
 */
public final class PriceFiles {

    public static final FileToIdConverter PRICES = FileToIdConverter.json("citymustgrow/price");
    public static final int DEFAULT_TARGET = 64;
    static final double MAX_RARITY = 10;

    /**
     * {@code {"base": 0.25, "target": 256, "per_villager": 16, "stalls": ["minecraft:armorer"]}}: emeralds
     * per unit at the target stock, and the professions whose stall (job site block) shows the good first.
     * {@code "rarity"} (0 by default) marks rare, valuable or useful goods the villages always welcome:
     * 1 useful (iron), 2 valuable (gold), 3 rare (diamonds); selling them earns up to three times the
     * usual standing ({@link com.devscafe.citymustgrow.core.trade.MarketInterest}).
     */
    public record PriceSpec(double base, int target, int perVillager, List<ResourceId> stalls, double rarity) {

        public PriceSpec {
            stalls = List.copyOf(stalls);
        }

        public PriceSpec(double base, int target, int perVillager, List<ResourceId> stalls) {
            this(base, target, perVillager, stalls, 0);
        }

        public PriceSpec(double base, int target, int perVillager) {
            this(base, target, perVillager, List.of());
        }
    }

    /** The goods and their prices, the goods of each profession's stall, and the rare goods' rarity. */
    public record Catalogue(PriceList prices, Map<ResourceId, Set<ResourceId>> stalls, Map<ResourceId, Double> rarities) {

        public static final Catalogue NONE = new Catalogue(PriceList.NONE, Map.of());

        public Catalogue {
            stalls = Map.copyOf(stalls);
            rarities = Map.copyOf(rarities);
        }

        public Catalogue(PriceList prices, Map<ResourceId, Set<ResourceId>> stalls) {
            this(prices, stalls, Map.of());
        }

        /** How rare a good is (0: not at all). */
        public double rarity(ResourceId item) {
            return rarities.getOrDefault(item, 0.0);
        }

        /** The goods shown first at a profession's stall (none for an unknown one). */
        public Set<ResourceId> stall(ResourceId profession) {
            return stalls.getOrDefault(profession, Set.of());
        }
    }

    /** {@code {"prices": {"minecraft:iron_ingot": {...}}}} */
    public record PriceFile(Map<ResourceId, PriceSpec> prices) {
    }

    private static final Codec<Double> POSITIVE_PRICE = Codec.DOUBLE.validate(price -> price > 0 && price <= PriceCurve.MAX_BASE_PRICE
            ? DataResult.success(price)
            : DataResult.error(() -> "price must be within 0.." + PriceCurve.MAX_BASE_PRICE + ": " + price));
    private static final Codec<Double> RARITY = Codec.doubleRange(0, MAX_RARITY);
    private static final Codec<Integer> TARGET = Codec.intRange(0, (int) PriceCurve.MAX_TARGET);

    public static final Codec<PriceSpec> PRICE = RecordCodecBuilder.create(instance -> instance.group(
            POSITIVE_PRICE.fieldOf("base").forGetter(PriceSpec::base),
            TARGET.optionalFieldOf("target", DEFAULT_TARGET).forGetter(PriceSpec::target),
            TARGET.optionalFieldOf("per_villager", 0).forGetter(PriceSpec::perVillager),
            VillageCodecs.RESOURCE_ID.listOf().optionalFieldOf("stalls", List.of()).forGetter(PriceSpec::stalls),
            RARITY.optionalFieldOf("rarity", 0.0).forGetter(PriceSpec::rarity)
    ).apply(instance, PriceSpec::new));

    public static final Codec<PriceFile> FILE = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, PRICE).fieldOf("prices").forGetter(PriceFile::prices)
    ).apply(instance, PriceFile::new));

    private PriceFiles() {
    }

    public static PriceList load(ResourceManager resources, Consumer<String> problems) {
        return loadCatalogue(resources, problems).prices();
    }

    public static Catalogue loadCatalogue(ResourceManager resources, Consumer<String> problems) {
        var files = new HashMap<Identifier, PriceFile>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, PRICES, JsonOps.INSTANCE, FILE, files);
        return new Catalogue(assemble(files, problems), stalls(files), rarities(files));
    }

    /** The rarity of each rare good; a later file's entry for an item replaces it. */
    static Map<ResourceId, Double> rarities(Map<Identifier, PriceFile> files) {
        var rarities = new TreeMap<ResourceId, Double>();
        new TreeMap<>(files).forEach((file, prices) -> prices.prices().forEach((item, spec) -> {
            if (spec.rarity() > 0) {
                rarities.put(item, spec.rarity());
            } else {
                rarities.remove(item);
            }
        }));
        return rarities;
    }

    /** Which goods each profession's stall shows first; a later file's entry for an item replaces its stalls. */
    static Map<ResourceId, Set<ResourceId>> stalls(Map<Identifier, PriceFile> files) {
        var byItem = new TreeMap<ResourceId, List<ResourceId>>();
        new TreeMap<>(files).forEach((file, prices) -> prices.prices().forEach((item, spec) -> byItem.put(item, spec.stalls())));
        var stalls = new TreeMap<ResourceId, Set<ResourceId>>();
        byItem.forEach((item, professions) -> professions.forEach(
                profession -> stalls.computeIfAbsent(profession, unused -> new TreeSet<>()).add(item)));
        var copy = new TreeMap<ResourceId, Set<ResourceId>>();
        stalls.forEach((profession, goods) -> copy.put(profession, Set.copyOf(goods)));
        return copy;
    }

    /** Emeralds are the currency: a price for them is reported and ignored. */
    static PriceList assemble(Map<Identifier, PriceFile> files, Consumer<String> problems) {
        var goods = new TreeMap<ResourceId, TradeGood>();
        new TreeMap<>(files).forEach((file, prices) -> prices.prices().forEach((item, spec) -> {
            if (item.equals(Market.CURRENCY)) {
                problems.accept("price file " + file + " prices " + item + ", the currency; ignored");
                return;
            }
            goods.put(item, new TradeGood(item, spec.base(), spec.target(), spec.perVillager()));
        }));
        return new PriceList(goods.values());
    }
}
