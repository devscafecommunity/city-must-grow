package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.persistence.LenientCodecs;
import com.devscafe.citymustgrow.common.persistence.VillageCodecs;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestLog;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The world's missions (decision missoes), kept with the overworld: the {@link QuestLog} as it was
 * saved. A mission that cannot be read is skipped (its problem simply gives a mission again).
 */
public final class QuestSavedData extends SavedData {

    public static final int FORMAT = 1;

    private static final Codec<InhabitantId> PERSON = UUIDUtil.CODEC.xmap(InhabitantId::new, InhabitantId::value);

    private static final Codec<Quest> QUEST = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("id").forGetter(Quest::id),
            Codec.STRING.fieldOf("source").forGetter(Quest::source),
            VillageCodecs.VILLAGE_ID.fieldOf("village").forGetter(Quest::village),
            Codec.STRING.fieldOf("origin").forGetter(Quest::origin),
            UUIDUtil.CODEC.fieldOf("player").forGetter(Quest::player),
            Codec.unboundedMap(Codec.STRING, PERSON).fieldOf("roles").forGetter(quest -> new TreeMap<>(quest.roles())),
            Codec.STRING.fieldOf("twist").forGetter(Quest::twist),
            Codec.LONG.fieldOf("accepted").forGetter(Quest::accepted),
            Codec.LONG.fieldOf("deadline").forGetter(Quest::deadline),
            Codec.INT.listOf().optionalFieldOf("done", List.of()).forGetter(Quest::done),
            Codec.STRING.xmap(Quest.State::valueOf, Quest.State::name).fieldOf("state").forGetter(Quest::state),
            Codec.STRING.optionalFieldOf("outcome", "").forGetter(Quest::outcome)
    ).apply(instance, (id, source, village, origin, player, roles, twist, accepted, deadline, done, state, outcome) ->
            new Quest(id, source, village, origin, player, ordered(roles), twist, accepted, deadline, done, state, outcome)));

    public static final Codec<QuestSavedData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("format").forGetter(data -> FORMAT),
            LenientCodecs.skipping(QUEST, "quest").fieldOf("quests").forGetter(data -> data.log.state().quests()),
            Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("resting", Map.of())
                    .forGetter(data -> new TreeMap<>(data.log.state().resting())),
            Codec.LONG.optionalFieldOf("next", 1L).forGetter(data -> data.log.state().next())
    ).apply(instance, (format, quests, resting, next) -> new QuestSavedData(QuestLog.restore(new QuestLog.State(quests, resting, next)))));

    public static final SavedDataType<QuestSavedData> TYPE = new SavedDataType<>(
            CityMustGrowApi.MOD_ID + "_quests", QuestSavedData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private final QuestLog log;

    public QuestSavedData() {
        this(new QuestLog());
    }

    private QuestSavedData(QuestLog log) {
        this.log = log;
    }

    /** The log; whoever changes it says so with {@link #setDirty()}. */
    public QuestLog log() {
        return log;
    }

    /**
     * The roles in the order a source names them (the giver first, then as the plan reads them):
     * a saved map has no order, so the giver leads and the rest follow by name.
     */
    private static Map<String, InhabitantId> ordered(Map<String, InhabitantId> roles) {
        var ordered = new java.util.LinkedHashMap<String, InhabitantId>();
        if (roles.containsKey(com.devscafe.citymustgrow.core.quest.QuestOffer.GIVER)) {
            ordered.put(com.devscafe.citymustgrow.core.quest.QuestOffer.GIVER, roles.get(com.devscafe.citymustgrow.core.quest.QuestOffer.GIVER));
        }
        new TreeMap<>(roles).forEach(ordered::putIfAbsent);
        return ordered;
    }
}
