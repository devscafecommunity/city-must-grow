package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.WindfallLog;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.TreeMap;

/** The caravan windfall memory (R1.28, R1.29) in the network's file, entry by entry. */
final class WindfallCodecs {

    private record Last(VillageId first, VillageId second, boolean outbound, long day) {
    }

    private record Count(VillageId village, int count) {
    }

    private static final Codec<Last> LAST = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("a").forGetter(Last::first),
            VillageCodecs.VILLAGE_ID.fieldOf("b").forGetter(Last::second),
            Codec.BOOL.fieldOf("outbound").forGetter(Last::outbound),
            Codec.LONG.fieldOf("day").forGetter(Last::day)
    ).apply(instance, Last::new));

    private static final Codec<Count> COUNT = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Count::village),
            Codec.INT.fieldOf("count").forGetter(Count::count)
    ).apply(instance, Count::new));

    static final Codec<WindfallLog.State> STATE = RecordCodecBuilder.create(instance -> instance.group(
            LenientCodecs.skipping(LAST, "windfall leg").fieldOf("last").forGetter(WindfallCodecs::lasts),
            Codec.LONG.fieldOf("week").forGetter(WindfallLog.State::week),
            Codec.INT.fieldOf("network_count").forGetter(WindfallLog.State::networkCount),
            LenientCodecs.skipping(COUNT, "windfall count").fieldOf("village_count").forGetter(WindfallCodecs::counts)
    ).apply(instance, WindfallCodecs::decode));

    private WindfallCodecs() {
    }

    private static WindfallLog.State decode(List<Last> lasts, long week, int networkCount, List<Count> counts) {
        var last = new TreeMap<WindfallLog.Leg, Long>();
        lasts.forEach(entry -> last.put(new WindfallLog.Leg(Link.between(entry.first(), entry.second()), entry.outbound()),
                entry.day()));
        var villages = new TreeMap<VillageId, Integer>();
        counts.forEach(entry -> villages.put(entry.village(), entry.count()));
        return new WindfallLog.State(last, week, networkCount, villages);
    }

    private static List<Last> lasts(WindfallLog.State state) {
        return state.last().entrySet().stream().map(entry -> new Last(entry.getKey().route().first(),
                entry.getKey().route().second(), entry.getKey().outbound(), entry.getValue())).toList();
    }

    private static List<Count> counts(WindfallLog.State state) {
        return state.villageCount().entrySet().stream().map(entry -> new Count(entry.getKey(), entry.getValue())).toList();
    }
}
