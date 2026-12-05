package com.devscafe.citymustgrow.common.request;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.ContentCodecs;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.request.RareEnchant;
import com.devscafe.citymustgrow.core.request.RequestOption;
import com.devscafe.citymustgrow.core.request.RequestRules;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ExtraCodecs;

/**
 * Requests to villagers from data packs: {@code data/<ns>/citymustgrow/request/*.json}. Files
 * merge in id order: the last file's numbers win, a later file's option for the same profession
 * and item (or rare enchantment) replaces the earlier one.
 */
public final class RequestFiles {

    public static final FileToIdConverter REQUESTS = FileToIdConverter.json("citymustgrow/request");

    private static final Codec<Map<ResourceId, Integer>> MATERIALS = Codec.unboundedMap(VillageCodecs.RESOURCE_ID,
            Codec.intRange(1, 64));

    private static final Codec<RequestOption> OPTION = ContentCodecs.guarded(RecordCodecBuilder.<RequestOption>create(instance ->
            instance.group(
                    VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(RequestOption::item),
                    MATERIALS.fieldOf("materials").forGetter(RequestOption::materials),
                    Codec.intRange(1, RequestOption.MAX_LEVEL).optionalFieldOf("min_level", 1).forGetter(RequestOption::minLevel),
                    Codec.intRange(0, 64).optionalFieldOf("vanilla_base", 1).forGetter(RequestOption::vanillaBase)
            ).apply(instance, RequestOption::new)));

    private static final Codec<RareEnchant> RARE = ContentCodecs.guarded(RecordCodecBuilder.<RareEnchant>create(instance ->
            instance.group(
                    VillageCodecs.RESOURCE_ID.fieldOf("enchantment").forGetter(RareEnchant::enchantment),
                    Codec.intRange(1, RequestOption.MAX_LEVEL).optionalFieldOf("min_level", RequestOption.MAX_LEVEL)
                            .forGetter(RareEnchant::minLevel),
                    Codec.intRange(1, 10).optionalFieldOf("level", 1).forGetter(RareEnchant::level),
                    longRange(0, 1024).optionalFieldOf("surcharge", 24L).forGetter(RareEnchant::surcharge)
            ).apply(instance, RareEnchant::new)));

    private static final Codec<RequestRules.Limits> LIMITS = ContentCodecs.guarded(RecordCodecBuilder.<RequestRules.Limits>create(
            instance -> {
                var d = RequestRules.Limits.defaults();
                return instance.group(
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("queue_per_villager", d.queuePerVillager())
                                .forGetter(RequestRules.Limits::queuePerVillager),
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("queue_per_player", d.queuePerPlayer())
                                .forGetter(RequestRules.Limits::queuePerPlayer),
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("weekly_per_villager", d.weeklyPerVillager())
                                .forGetter(RequestRules.Limits::weeklyPerVillager),
                        ExtraCodecs.POSITIVE_INT.optionalFieldOf("weekly_per_player", d.weeklyPerPlayer())
                                .forGetter(RequestRules.Limits::weeklyPerPlayer)
                ).apply(instance, RequestRules.Limits::new);
            }));

    /** Every number optional with the shipped default. */
    public static final Codec<RequestRules> RULES = ContentCodecs.guarded(RecordCodecBuilder.<RequestRules>create(instance -> {
        var d = RequestRules.defaults();
        return instance.group(
                Codec.unboundedMap(VillageCodecs.RESOURCE_ID, OPTION.listOf()).optionalFieldOf("professions", Map.of())
                        .forGetter(RequestRules::professions),
                RARE.listOf().optionalFieldOf("rare", List.of()).forGetter(RequestRules::rare),
                Codec.INT.listOf().optionalFieldOf("window_tops", d.windowTops()).forGetter(RequestRules::windowTops),
                Codec.intRange(RequestRules.WHOLE, 10_000).optionalFieldOf("premium_permille", d.premiumPermille())
                        .forGetter(RequestRules::premiumPermille),
                longRange(1, 64).optionalFieldOf("min_fee", d.minFee()).forGetter(RequestRules::minFee),
                longRange(0, 24_000L * 7).optionalFieldOf("work_ticks", d.workTicks()).forGetter(RequestRules::workTicks),
                LIMITS.optionalFieldOf("limits", d.limits()).forGetter(RequestRules::limits)
        ).apply(instance, RequestRules::new);
    }));

    private static Codec<Long> longRange(long min, long max) {
        return Codec.LONG.validate(value -> value >= min && value <= max
                ? DataResult.success(value)
                : DataResult.error(() -> "must be within " + min + ".." + max + ": " + value));
    }

    private RequestFiles() {
    }

    public static RequestRules load(ResourceManager resources, Consumer<String> problems) {
        return merge(ContentLoader.scan(resources, REQUESTS, RULES, problems));
    }

    /** Files in id order; the last one's numbers, everyone's options. */
    static RequestRules merge(Map<Identifier, RequestRules> files) {
        if (files.isEmpty()) {
            return RequestRules.defaults();
        }
        var sorted = new TreeMap<>(files);
        var last = sorted.lastEntry().getValue();
        var professions = new TreeMap<ResourceId, Map<ResourceId, RequestOption>>();
        var rare = new TreeMap<ResourceId, RareEnchant>();
        sorted.values().forEach(file -> {
            file.professions().forEach((profession, options) -> options.forEach(option ->
                    professions.computeIfAbsent(profession, id -> new TreeMap<>()).put(option.item(), option)));
            file.rare().forEach(entry -> rare.put(entry.enchantment(), entry));
        });
        var merged = new TreeMap<ResourceId, List<RequestOption>>();
        professions.forEach((profession, options) -> merged.put(profession, List.copyOf(options.values())));
        var rareInOrder = new java.util.ArrayList<RareEnchant>();
        if (rare.containsKey(RareEnchant.MENDING)) {
            rareInOrder.add(rare.remove(RareEnchant.MENDING));
        }
        rareInOrder.addAll(rare.values());
        return new RequestRules(merged, rareInOrder, last.windowTops(), last.premiumPermille(), last.minFee(), last.workTicks(),
                last.limits());
    }
}
