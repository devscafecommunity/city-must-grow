package com.devscafe.citymustgrow.common.social;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.social.Acquaintances;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Conversation;
import com.devscafe.citymustgrow.core.social.Courtship;
import com.devscafe.citymustgrow.core.social.Deed;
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
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * How the people of each village stand with the players ({@code data/citymustgrow_social.dat} per
 * dimension, decisions conversas-e-relacoes and vida-social-e-gente-propria): their relations, the
 * favours they asked and what else they keep of each player; each player's conduct, courtship or
 * marriage; and the words of what was done that are still to spread.
 */
public final class SocialSavedData extends SavedData {

    /**
     * 1: relations and favours per village; 2: and ties, a memory; 3: and pressing, refusals,
     * courting closed, the players' conduct and hearts, and the words to spread; 4: and the kind of
     * each player's marriage (read as noble when absent).
     */
    public static final int FORMAT = 4;

    private static final Codec<Memory> MEMORY = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.xmap(name -> Memory.Kind.valueOf(name.toUpperCase(Locale.ROOT)), Memory.Kind::key)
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

    private static final Codec<Conversation.Topic> TOPIC = Codec.STRING.xmap(
            name -> Conversation.Topic.valueOf(name.toUpperCase(Locale.ROOT)), topic -> topic.name().toLowerCase(Locale.ROOT));

    /** One person and one player of one village, as saved. */
    record Saved(VillageId village, UUID person, UUID player, int value, long lastTalk, long giftDay, int giftsToday,
                 Optional<Favour> favour, long gestureDay, long keepsakeDay, long hearsayDay, Optional<Memory> memory,
                 long speechDay, Optional<Conversation.Topic> refused, long refusedDay, long courtClosedUntil) {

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
                MEMORY.lenientOptionalFieldOf("memory").forGetter(Saved::memory),
                Codec.LONG.optionalFieldOf("speech_day", -1L).forGetter(Saved::speechDay),
                TOPIC.lenientOptionalFieldOf("refused").forGetter(Saved::refused),
                Codec.LONG.optionalFieldOf("refused_day", -1L).forGetter(Saved::refusedDay),
                Codec.LONG.optionalFieldOf("court_closed_until", -1L).forGetter(Saved::courtClosedUntil)
        ).apply(instance, Saved::new));

        Ties ties() {
            return new Ties(gestureDay, keepsakeDay, hearsayDay, memory, speechDay,
                    refused.map(topic -> new Ties.Refusal(topic, refusedDay)), courtClosedUntil);
        }
    }

    /** A player's conduct, as saved. */
    record SavedConduct(UUID player, int generosity, int honesty, int mercy, int valor) {

        static final Codec<SavedConduct> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("player").forGetter(SavedConduct::player),
                Codec.INT.optionalFieldOf("generosity", 0).forGetter(SavedConduct::generosity),
                Codec.INT.optionalFieldOf("honesty", 0).forGetter(SavedConduct::honesty),
                Codec.INT.optionalFieldOf("mercy", 0).forGetter(SavedConduct::mercy),
                Codec.INT.optionalFieldOf("valor", 0).forGetter(SavedConduct::valor)
        ).apply(instance, SavedConduct::new));
    }

    private static final Codec<Courtship> COURTSHIP = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Courtship::village),
            UUIDUtil.CODEC.xmap(InhabitantId::new, InhabitantId::value).fieldOf("person").forGetter(Courtship::person),
            Codec.INT.fieldOf("progress").forGetter(Courtship::progress),
            Codec.LONG.optionalFieldOf("last_scene", -1L).forGetter(Courtship::lastScene),
            Codec.LONG.fieldOf("since").forGetter(Courtship::since)
    ).apply(instance, Courtship::new));

    private static final Codec<Courtship.Marriage> MARRIAGE = RecordCodecBuilder.create(instance -> instance.group(
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Courtship.Marriage::village),
            UUIDUtil.CODEC.xmap(InhabitantId::new, InhabitantId::value).fieldOf("spouse").forGetter(Courtship.Marriage::spouse),
            Codec.LONG.fieldOf("since").forGetter(Courtship.Marriage::since),
            Codec.BOOL.optionalFieldOf("widowed", false).forGetter(Courtship.Marriage::widowed),
            VillageCodecs.WEDDING_KIND.lenientOptionalFieldOf("kind", com.devscafe.citymustgrow.core.village.Wedding.Kind.NOBLE)
                    .forGetter(Courtship.Marriage::kind)
    ).apply(instance, Courtship.Marriage::new));

    /** A player's heart, as saved. */
    record SavedHeart(UUID player, Optional<Courtship> courting, Optional<Courtship.Marriage> married) {

        static final Codec<SavedHeart> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("player").forGetter(SavedHeart::player),
                COURTSHIP.lenientOptionalFieldOf("courting").forGetter(SavedHeart::courting),
                MARRIAGE.lenientOptionalFieldOf("married").forGetter(SavedHeart::married)
        ).apply(instance, SavedHeart::new));
    }

    /** A word still to spread in a village, as saved. */
    record SavedWord(VillageId village, UUID person, UUID player, Deed deed, long day, List<UUID> knew) {

        static final Codec<SavedWord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(SavedWord::village),
                UUIDUtil.CODEC.fieldOf("person").forGetter(SavedWord::person),
                UUIDUtil.CODEC.fieldOf("player").forGetter(SavedWord::player),
                Codec.STRING.xmap(name -> Deed.valueOf(name.toUpperCase(Locale.ROOT)), deed -> deed.name().toLowerCase(Locale.ROOT))
                        .fieldOf("deed").forGetter(SavedWord::deed),
                Codec.LONG.fieldOf("day").forGetter(SavedWord::day),
                UUIDUtil.CODEC.listOf().optionalFieldOf("knew", List.of()).forGetter(SavedWord::knew)
        ).apply(instance, SavedWord::new));
    }

    public static final Codec<SocialSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(Saved.CODEC, "relation").fieldOf("relations").forGetter(SocialSavedData::saved),
            LenientCodecs.skipping(SavedConduct.CODEC, "conduct").optionalFieldOf("conduct", List.of())
                    .forGetter(SocialSavedData::savedConduct),
            LenientCodecs.skipping(SavedHeart.CODEC, "heart").optionalFieldOf("hearts", List.of())
                    .forGetter(SocialSavedData::savedHearts),
            LenientCodecs.skipping(SavedWord.CODEC, "word").optionalFieldOf("words", List.of())
                    .forGetter(SocialSavedData::savedWords)
    ).apply(instance, (format, saved, conduct, hearts, words) -> new SocialSavedData(saved, conduct, hearts, words)));

    public static final SavedDataType<SocialSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_social", SocialSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final TreeMap<VillageId, Acquaintances> villages = new TreeMap<>();
    private final TreeMap<UUID, Conduct> conduct = new TreeMap<>();
    private final TreeMap<UUID, Courtship.Heart> hearts = new TreeMap<>();

    public SocialSavedData() {
    }

    private SocialSavedData(List<Saved> saved, List<SavedConduct> conducts, List<SavedHeart> savedHearts, List<SavedWord> words) {
        var byVillage = new TreeMap<VillageId, List<Acquaintances.Entry>>();
        saved.forEach(entry -> byVillage.computeIfAbsent(entry.village(), id -> new ArrayList<>())
                .add(new Acquaintances.Entry(new InhabitantId(entry.person()), entry.player(),
                        new Relation(entry.value(), entry.lastTalk(), entry.giftDay(), entry.giftsToday()), entry.favour(),
                        entry.ties())));
        byVillage.forEach((village, entries) -> of(village).restore(entries));
        conducts.forEach(entry -> conduct.put(entry.player(),
                new Conduct(entry.generosity(), entry.honesty(), entry.mercy(), entry.valor())));
        savedHearts.forEach(entry -> hearts.put(entry.player(), new Courtship.Heart(entry.courting(), entry.married())));
        var wordsByVillage = new TreeMap<VillageId, List<Acquaintances.Word>>();
        words.forEach(word -> wordsByVillage.computeIfAbsent(word.village(), id -> new ArrayList<>())
                .add(new Acquaintances.Word(new InhabitantId(word.person()), word.player(), word.deed(), word.day(),
                        word.knew().stream().map(InhabitantId::new).toList())));
        wordsByVillage.forEach((village, list) -> of(village).restoreWords(list));
    }

    /** The relations of {@code village}'s people; whoever changes them says so with {@link #setDirty()}. */
    public Acquaintances of(VillageId village) {
        return villages.computeIfAbsent(village, id -> new Acquaintances());
    }

    /** What {@code player} has shown of themselves. */
    public Conduct conduct(UUID player) {
        return conduct.getOrDefault(player, Conduct.UNKNOWN);
    }

    /** {@code player} did something that tells of them. */
    public Conduct showed(UUID player, Conduct.Event event) {
        var after = conduct(player).after(event);
        conduct.put(player, after);
        setDirty();
        return after;
    }

    /** Sets what {@code player} has shown of themselves (an operator's command). */
    public void setConduct(UUID player, Conduct shown) {
        conduct.put(player, shown);
        setDirty();
    }

    /** Who {@code player} courts or married. */
    public Courtship.Heart heart(UUID player) {
        return hearts.getOrDefault(player, Courtship.Heart.FREE);
    }

    public void setHeart(UUID player, Courtship.Heart heart) {
        if (heart.free()) {
            hearts.remove(player);
        } else {
            hearts.put(player, heart);
        }
        setDirty();
    }

    /** Every player's heart, for the daily look at the married (a spouse who died leaves a widow). */
    public java.util.Map<UUID, Courtship.Heart> hearts() {
        return java.util.Collections.unmodifiableMap(hearts);
    }

    private List<Saved> saved() {
        var saved = new ArrayList<Saved>();
        villages.forEach((village, acquaintances) -> acquaintances.entries().forEach(entry -> {
            var ties = entry.ties();
            saved.add(new Saved(village, entry.person().value(), entry.player(), entry.relation().value(),
                    entry.relation().lastTalk(), entry.relation().giftDay(), entry.relation().giftsToday(), entry.favour(),
                    ties.gestureDay(), ties.keepsakeDay(), ties.hearsayDay(), ties.memory(), ties.speechDay(),
                    ties.refused().map(Ties.Refusal::topic), ties.refused().map(Ties.Refusal::day).orElse(-1L), ties.courtClosedUntil()));
        }));
        return saved;
    }

    private List<SavedConduct> savedConduct() {
        var saved = new ArrayList<SavedConduct>();
        conduct.forEach((player, shown) -> saved.add(new SavedConduct(player, shown.generosity(), shown.honesty(), shown.mercy(),
                shown.valor())));
        return saved;
    }

    private List<SavedHeart> savedHearts() {
        var saved = new ArrayList<SavedHeart>();
        hearts.forEach((player, heart) -> saved.add(new SavedHeart(player, heart.courting(), heart.married())));
        return saved;
    }

    private List<SavedWord> savedWords() {
        var saved = new ArrayList<SavedWord>();
        villages.forEach((village, acquaintances) -> acquaintances.words().forEach(word -> saved.add(new SavedWord(village,
                word.person().value(), word.player(), word.deed(), word.day(), word.knew().stream().map(InhabitantId::value).toList()))));
        return saved;
    }
}
