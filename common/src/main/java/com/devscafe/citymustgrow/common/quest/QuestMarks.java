package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestOffer;
import com.devscafe.citymustgrow.core.quest.QuestTargets;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The missions on the kingdom's map (decision missoes, «No mapa»): for each mission a player is
 * doing, the giver, the people still to see and the places still to go to ({@link QuestTargets}, read
 * from the plan its source makes again of the offer), each person where their body stands if it is in
 * the world now, else at their village's center, each place where it is; and what every village of
 * the map offers, at its giver's.
 */
public final class QuestMarks {

    private final Quests quests;

    public QuestMarks(Quests quests) {
        this.quests = quests;
    }

    /** {@code player}'s missions being done in villages of {@code level}, the newest first. */
    public List<KingdomMap.QuestPin> taken(ServerPlayer player, ServerLevel level) {
        var villages = villages(level);
        long day = Quests.today(level);
        var pins = new ArrayList<KingdomMap.QuestPin>();
        for (var quest : Quests.data(level).log().active(player.getUUID())) {
            villages.find(quest.village()).ifPresent(village -> pins.add(taken(level, village, quest, day)));
        }
        return pins;
    }

    /** What each of {@code villages} offers today, at its giver's. */
    public List<KingdomMap.QuestPin> offered(ServerLevel level, List<Village> villages) {
        var pins = new ArrayList<KingdomMap.QuestPin>();
        for (var village : villages) {
            for (var offer : quests.board(level, village)) {
                var plan = quests.plan(village, offer);
                var giver = where(level, village, offer.giver());
                pins.add(new KingdomMap.QuestPin(0, offer.source(), offer.origin(), VillagerSocial.spoken(plan.title()), village.name(),
                        name(village, offer.giver()), giver.at(), List.of(), plan.days()));
            }
        }
        return pins;
    }

    private KingdomMap.QuestPin taken(ServerLevel level, Village village, Quest quest, long day) {
        var plan = quests.plan(village, quest.offer());
        var targets = QuestTargets.next(quest, plan).stream().map(target -> target.kind() == QuestTargets.Kind.GO
                ? place(quest, target.role())
                : person(level, village, quest, target)).toList();
        return new KingdomMap.QuestPin(quest.id(), quest.source(), quest.origin(), VillagerSocial.spoken(plan.title()), village.name(),
                name(village, quest.roles().get(QuestOffer.GIVER)), where(level, village, quest.giver()).at(), targets,
                (int) Math.min(Integer.MAX_VALUE, quest.daysLeft(day)));
    }

    private static KingdomMap.Target person(ServerLevel level, Village village, Quest quest, QuestTargets.Target target) {
        var person = quest.roles().get(target.role());
        var at = where(level, village, person);
        return new KingdomMap.Target(target.kind() == QuestTargets.Kind.SETTLE, name(village, person), at.at(), at.seen());
    }

    /** A place of {@code quest} (decision missoes §11): where it is, its own name if it has one, and its kind. */
    static KingdomMap.Target place(Quest quest, String name) {
        var place = Optional.ofNullable(quest.places().get(name));
        var at = place.map(found -> new KingdomMap.Point(found.at().x(), found.at().z())).orElse(new KingdomMap.Point(0, 0));
        return new KingdomMap.Target(false, place.map(com.devscafe.citymustgrow.core.quest.Place::name).orElse(""), at, true, name);
    }

    /** A place on the map, and whether it is where someone's body stands now. */
    record Where(KingdomMap.Point at, boolean seen) {
    }

    /** Where {@code person} is: their body, if it is in the world now; else their village's center. */
    static Where where(ServerLevel level, Village village, InhabitantId person) {
        return Optional.ofNullable(person).flatMap(village.census()::find).flatMap(Inhabitant::body)
                .map(level::getEntity)
                .map(body -> new Where(new KingdomMap.Point(body.getBlockX(), body.getBlockZ()), true))
                .orElseGet(() -> new Where(new KingdomMap.Point(village.site().center().x(), village.site().center().z()), false));
    }

    private static String name(Village village, InhabitantId person) {
        return Optional.ofNullable(person).flatMap(village.census()::find).map(Inhabitant::fullName).orElse("");
    }

    private static VillagesSavedData villages(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
    }
}
