package com.devscafe.citymustgrow.common.profession;

import com.devscafe.citymustgrow.api.ResourceId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * What a trade sells and buys, level by level, from data packs:
 * {@code data/<ns>/citymustgrow/offers/<profession>.json}, the file's id the profession's
 * ({@code citymustgrow:baker}). The people of a trade with offers here take theirs from them, two
 * new ones at each level as vanilla's villagers do; a trade with none keeps vanilla's
 * ({@code VillagerTrades}). So a data pack can give the mod's trades other wares, or a vanilla trade
 * offers of its own.
 * <pre>{@code
 * {"levels": {"1": [{"wants": {"id": "minecraft:wheat", "count": 20}, "gives": {"id": "minecraft:emerald"},
 *                    "max_uses": 16, "xp": 2, "price_multiplier": 0.05}, ...],
 *             "2": [...], "3": [...], "4": [...], "5": [...]}}
 * }</pre>
 * {@code also} is an optional second thing wanted. Files that do not parse, levels that are not 1 to
 * 5 and offers naming unknown items are reported and left out.
 */
public final class OwnTrades {

    public static final FileToIdConverter OFFERS = FileToIdConverter.json("citymustgrow/offers");
    /** A villager's trade levels: novice to master. */
    public static final int FIRST_LEVEL = 1;
    public static final int LAST_LEVEL = 5;

    /** A stack of something: an item and how many. */
    public record Ware(Identifier id, int count) {

        public static final Codec<Ware> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("id").forGetter(Ware::id),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Ware::count)
        ).apply(instance, Ware::new));
    }

    /** One offer: what is wanted (one or two things) for what is given, how often, and what it teaches. */
    public record Offer(Ware wants, Optional<Ware> also, Ware gives, int maxUses, int xp, float priceMultiplier) {

        public static final Codec<Offer> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Ware.CODEC.fieldOf("wants").forGetter(Offer::wants),
                Ware.CODEC.optionalFieldOf("also").forGetter(Offer::also),
                Ware.CODEC.fieldOf("gives").forGetter(Offer::gives),
                Codec.intRange(1, 64).optionalFieldOf("max_uses", 12).forGetter(Offer::maxUses),
                Codec.intRange(0, 64).optionalFieldOf("xp", 2).forGetter(Offer::xp),
                Codec.floatRange(0, 1).optionalFieldOf("price_multiplier", 0.05f).forGetter(Offer::priceMultiplier)
        ).apply(instance, Offer::new));

        /** The vanilla offer, fresh; empty if an item is unknown (a pack that names another mod's). */
        public Optional<MerchantOffer> make() {
            var wanted = cost(wants);
            var second = also.map(OwnTrades::cost);
            var given = BuiltInRegistries.ITEM.getOptional(gives.id());
            if (wanted.isEmpty() || second.filter(Optional::isEmpty).isPresent() || given.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new MerchantOffer(wanted.get(), second.flatMap(cost -> cost), new ItemStack(given.get(), gives.count()),
                    maxUses, xp, priceMultiplier));
        }

        /** The items it names. */
        public List<Identifier> items() {
            var items = new ArrayList<Identifier>();
            items.add(wants.id());
            also.ifPresent(ware -> items.add(ware.id()));
            items.add(gives.id());
            return items;
        }
    }

    /** A file: the offers of each level, by the level's number. */
    public record OffersFile(Map<String, List<Offer>> levels) {

        public static final Codec<OffersFile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.unboundedMap(Codec.STRING, Offer.CODEC.listOf()).fieldOf("levels").forGetter(OffersFile::levels)
        ).apply(instance, OffersFile::new));
    }

    private static volatile Map<ResourceId, Map<Integer, List<Offer>>> loaded = Map.of();

    private OwnTrades() {
    }

    private static Optional<ItemCost> cost(Ware ware) {
        return BuiltInRegistries.ITEM.getOptional(ware.id()).map(item -> new ItemCost(item, ware.count()));
    }

    /** The offers of {@code profession} at {@code level}, if data packs give it any. */
    public static Optional<List<Offer>> of(ResourceId profession, int level) {
        var byLevel = loaded.get(profession);
        return byLevel == null ? Optional.empty() : Optional.ofNullable(byLevel.get(level));
    }

    /** Whether data packs give {@code profession} offers of its own. */
    public static boolean has(ResourceId profession) {
        return loaded.containsKey(profession);
    }

    /** The trades with offers of their own. */
    public static java.util.Set<ResourceId> trades() {
        return loaded.keySet();
    }

    /** Replaces what is loaded (the reload listener, on the server thread). */
    public static void use(Map<ResourceId, Map<Integer, List<Offer>>> offers) {
        loaded = Map.copyOf(offers);
    }

    /** Reads every offers file. */
    public static Map<ResourceId, Map<Integer, List<Offer>>> load(ResourceManager resources, Consumer<String> problems) {
        var files = new HashMap<Identifier, OffersFile>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, OFFERS, JsonOps.INSTANCE, OffersFile.CODEC, files);
        return assemble(files, problems);
    }

    /** The files' offers by trade and level; bad levels and offers of unknown items are reported and left out. */
    public static Map<ResourceId, Map<Integer, List<Offer>>> assemble(Map<Identifier, OffersFile> files, Consumer<String> problems) {
        var trades = new TreeMap<ResourceId, Map<Integer, List<Offer>>>();
        files.forEach((file, offers) -> {
            var trade = ResourceId.of(file.getNamespace(), file.getPath());
            var byLevel = new TreeMap<Integer, List<Offer>>();
            offers.levels().forEach((name, list) -> {
                int level;
                try {
                    level = Integer.parseInt(name);
                } catch (NumberFormatException notANumber) {
                    level = -1;
                }
                if (level < FIRST_LEVEL || level > LAST_LEVEL) {
                    problems.accept("offers of " + trade + ": no level " + name);
                    return;
                }
                var known = new ArrayList<Offer>();
                for (var offer : list) {
                    var unknown = offer.items().stream().filter(item -> !BuiltInRegistries.ITEM.containsKey(item)).toList();
                    if (unknown.isEmpty()) {
                        known.add(offer);
                    } else {
                        problems.accept("offers of " + trade + " at level " + level + ": unknown items " + unknown);
                    }
                }
                byLevel.put(level, List.copyOf(known));
            });
            trades.put(trade, java.util.Collections.unmodifiableMap(byLevel));
        });
        return trades;
    }
}
