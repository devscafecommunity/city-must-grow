package com.devscafe.citymustgrow.common.social;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.social.Acquaintances;
import com.devscafe.citymustgrow.core.social.Favour;
import com.devscafe.citymustgrow.core.social.Memory;
import com.devscafe.citymustgrow.core.social.Relation;
import com.devscafe.citymustgrow.core.social.Ties;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * How the people of each village stand with the players ({@code data/citymustgrow_social.dat} per
 * dimension, decision conversas-e-relacoes): their relations and the favours they asked.
 */
public final class SocialSavedData extends SavedData {

    /** 1: relations and favours per village; 2: and what else each keeps of each player (ties, a memory). */
    public static final int FORMAT = 2;

    private static final Codec<Memory> MEMORY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.xmap(name -> Memory.Kind.valueOf(name.toUpperCase(java.util.Locale.ROOT)), Memory.Kind::key)
                    .fieldOf("kind").forGetter(Memory::kind),
            Codec.LONG.fieldOf("day").forGetter(Memory::day),
            VillageCodecs.RESOURCE_ID.lenientOptionalFieldOf("item").forGetter(Memory::item),
            Codec.BOOL.optionalFieldOf("told", false).forGetter(Memory::told)
    ).apply(instance, Memory::new));

    private static final Codec<Favour> FAVOUR = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.RESOURCE_ID.fieldOf("item").forGetter(Favour::item),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("wanted").forGetter(Favour::wanted),
            Codec.INT.fieldOf("brought").forGetter(Favour::brought),
            Codec.LONG.fieldOf("asked").forGetter(Favour::asked)
    ).apply(instance, Favour::new));

    /** One person and one player of one village, as saved. */
    record Saved(VillageId village, UUID person, UUID player, int value, long lastTalk, long giftDay, int giftsToday,
                 Optional<Favour> favour, long gestureDay, long keepsakeDay, long hearsayDay, Optional<Memory> memory) {

        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Saved::village),
                UUIDUtil.CODEC.fieldOf("person").forGetter(Saved::person),
                UUIDUtil.CODEC.fieldOf("player").forGetter(Saved::player),
                Codec.intRange(Relation.MIN, Relation.MAX).fieldOf("value").forGetter(Saved::value),
                Codec.LONG.fieldOf("last_talk").forGetter(Saved::lastTalk),
                Codec.LONG.fieldOf("gift_day").forGetter(Saved::giftDay),
                Codec.INT.fieldOf("gifts_today").forGetter(Saved::giftsToday),
                FAVOUR.lenientOptionalFieldOf("favour").forGetter(Saved::favour),
                Codec.LONG.optionalFieldOf("gesture_day", -1L).forGetter(Saved::gestureDay),
                Codec.LONG.optionalFieldOf("keepsake_day", -1L).forGetter(Saved::keepsakeDay),
                Codec.LONG.optionalFieldOf("hearsay_day", -1L).forGetter(Saved::hearsayDay),
                MEMORY.lenientOptionalFieldOf("memory").forGetter(Saved::memory)
        ).apply(instance, Saved::new));
    }

    public static final Codec<SocialSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(Saved.CODEC, "relation").fieldOf("relations").forGetter(SocialSavedData::saved)
    ).apply(instance, (format, saved) -> new SocialSavedData(saved)));

    public static final SavedDataType<SocialSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_social", SocialSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, Acquaintances> villages = new TreeMap<>();

    public SocialSavedData() {
    }

    private SocialSavedData(List<Saved> saved) {
        var byVillage = new TreeMap<VillageId, List<Acquaintances.Entry>>();
        saved.forEach(entry -> byVillage.computeIfAbsent(entry.village(), id -> new ArrayList<>())
                .add(new Acquaintances.Entry(new InhabitantId(entry.person()), entry.player(),
                        new Relation(entry.value(), entry.lastTalk(), entry.giftDay(), entry.giftsToday()), entry.favour(),
                        new Ties(entry.gestureDay(), entry.keepsakeDay(), entry.hearsayDay(), entry.memory()))));
        byVillage.forEach((village, entries) -> of(village).restore(entries));
    }

    /** The relations of {@code village}'s people; whoever changes them says so with {@link #setDirty()}. */
    public Acquaintances of(VillageId village) {
        return villages.computeIfAbsent(village, id -> new Acquaintances());
    }

    private List<Saved> saved() {
        var saved = new ArrayList<Saved>();
        villages.forEach((village, acquaintances) -> acquaintances.entries().forEach(entry -> saved.add(new Saved(village,
                entry.person().value(), entry.player(), entry.relation().value(), entry.relation().lastTalk(),
                entry.relation().giftDay(), entry.relation().giftsToday(), entry.favour(), entry.ties().gestureDay(),
                entry.ties().keepsakeDay(), entry.ties().hearsayDay(), entry.ties().memory()))));
        return saved;
    }
}
