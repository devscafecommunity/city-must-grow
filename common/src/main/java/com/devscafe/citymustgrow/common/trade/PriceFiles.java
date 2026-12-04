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
import java.util.Map;
import java.util.TreeMap;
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

    /** {@code {"base": 0.25, "target": 256, "per_villager": 16}}: emeralds per unit at the target stock. */
    public record PriceSpec(double base, int target, int perVillager) {
    }

    /** {@code {"prices": {"minecraft:iron_ingot": {...}}}} */
    public record PriceFile(Map<ResourceId, PriceSpec> prices) {
    }

    private static final Codec<Double> POSITIVE_PRICE = Codec.DOUBLE.validate(price -> price > 0 && price <= PriceCurve.MAX_BASE_PRICE
            ? DataResult.success(price)
            : DataResult.error(() -> "price must be within 0.." + PriceCurve.MAX_BASE_PRICE + ": " + price));
    private static final Codec<Integer> TARGET = Codec.intRange(0, (int) PriceCurve.MAX_TARGET);

    public static final Codec<PriceSpec> PRICE = RecordCodecBuilder.create(instance -> instance.group(
            POSITIVE_PRICE.fieldOf("base").forGetter(PriceSpec::base),
            TARGET.optionalFieldOf("target", DEFAULT_TARGET).forGetter(PriceSpec::target),
            TARGET.optionalFieldOf("per_villager", 0).forGetter(PriceSpec::perVillager)
    ).apply(instance, PriceSpec::new));

    public static final Codec<PriceFile> FILE = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(VillageCodecs.RESOURCE_ID, PRICE).fieldOf("prices").forGetter(PriceFile::prices)
    ).apply(instance, PriceFile::new));

    private PriceFiles() {
    }

    public static PriceList load(ResourceManager resources, Consumer<String> problems) {
        var files = new HashMap<Identifier, PriceFile>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, PRICES, JsonOps.INSTANCE, FILE, files);
        return assemble(files, problems);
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
