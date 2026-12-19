package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.social.SocialSavedData;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.quest.Effect;
import com.devscafe.citymustgrow.core.quest.Quest;
import com.devscafe.citymustgrow.core.quest.QuestBoard;
import com.devscafe.citymustgrow.core.quest.QuestContext;
import com.devscafe.citymustgrow.core.quest.QuestLog;
import com.devscafe.citymustgrow.core.quest.QuestOffer;
import com.devscafe.citymustgrow.core.quest.QuestPlan;
import com.devscafe.citymustgrow.core.quest.QuestSource;
import com.devscafe.citymustgrow.core.quest.RivalsSource;
import com.devscafe.citymustgrow.core.quest.RumourSource;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.QuestList;
import com.devscafe.citymustgrow.protocol.QuestView;
import com.devscafe.citymustgrow.protocol.Spoken;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.IntStream;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The missions in the world (decision missoes): what a village's board offers, what a person's card
 * shows of them, taking one, asking someone about it, settling it and what that does (relations,
 * conduct, the treasury's emeralds), giving it up, and the journal. The rules are the core's
 * ({@link QuestLog}, {@link QuestBoard}, the {@link QuestSource}s); the log is saved with the overworld.
 * A mission whose people died or left, or whose village is gone, fails at the next look.
 */
public final class Quests {

    /** Every source of missions, in the order the board reads them. */
    public static final List<QuestSource> SOURCES = List.of(new RivalsSource(), new RumourSource());
    /** What giving a mission up costs with its giver. */
    static final int ABANDONED = -5;
    private static final com.devscafe.citymustgrow.api.ResourceId EMERALD = com.devscafe.citymustgrow.api.ResourceId.parse("emerald");

    private final Map<String, QuestSource> sources = new LinkedHashMap<>();
    private final BiPredicate<ServerLevel, Village> enabled;

    /** {@code enabled}: whether missions run for a village of a level (the {@code QUESTS} switch). */
    public Quests(BiPredicate<ServerLevel, Village> enabled) {
        SOURCES.forEach(source -> sources.put(source.id(), source));
        this.enabled = enabled;
    }

    /** The world's missions. */
    public static QuestSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(QuestSavedData.TYPE);
    }

    /** The day missions count by: the overworld's. */
    public static long today(ServerLevel level) {
        return GameTime.day(level.getServer().overworld().getGameTime());
    }

    private static VillagesSavedData villages(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
    }

    /** What {@code village} offers today: none with missions switched off for it. */
    public List<QuestOffer> board(ServerLevel level, Village village) {
        if (!enabled.test(level, village)) {
            return List.of();
        }
        lapse(level);
        long day = today(level);
        var context = new QuestContext(village.id(), QuestContext.grown(village.census().livingPeople(), day), day);
        return QuestBoard.offers(SOURCES, context, data(level).log());
    }

    /** The plan of a mission of {@code village}: its source's, with the census's names. */
    QuestPlan plan(Village village, QuestOffer offer) {
        Function<InhabitantId, String> names = id -> village.census().find(id).map(Inhabitant::fullName).orElse("?");
        return sources.get(offer.source()).plan(offer, names);
    }

    private Optional<QuestPlan> plan(ServerLevel level, Quest quest) {
        return villages(level).find(quest.village()).filter(village -> sources.containsKey(quest.source()))
                .map(village -> plan(village, quest.offer()));
    }

    /**
     * The missions about {@code person} for {@code player}: what they offer, the player's missions
     * with a step waiting on them or to settle with them.
     */
    public List<QuestView> forCard(ServerPlayer player, ServerLevel level, Village village, Inhabitant person) {
        var views = new ArrayList<QuestView>();
        board(level, village).stream().filter(offer -> offer.giver().equals(person.id()))
                .forEach(offer -> views.add(offered(village, offer)));
        for (var quest : data(level).log().active(player.getUUID())) {
            var plan = plan(level, quest);
            if (plan.isPresent() && (quest.giver().equals(person.id()) || waitsOn(quest, plan.get(), person.id()))) {
                views.add(view(village, quest, plan.get(), Optional.of(person.id()), today(level)));
            }
        }
        return views;
    }

    private static boolean waitsOn(Quest quest, QuestPlan plan, InhabitantId person) {
        return IntStream.range(0, plan.steps().size())
                .anyMatch(index -> !quest.done(index) && person.equals(quest.roles().get(plan.steps().get(index).role())));
    }

    /** {@code player} takes what {@code village} offers by {@code origin}, from {@code at} if on a card. Whether taken. */
    public boolean accept(ServerPlayer player, ServerLevel level, Village village, String origin, Optional<InhabitantId> at) {
        var offer = board(level, village).stream()
                .filter(found -> found.origin().equals(origin) && at.map(found.giver()::equals).orElse(true)).findFirst();
        if (offer.isEmpty()) {
            return false;
        }
        var log = data(level).log();
        long day = today(level);
        var refused = log.refusal(player.getUUID(), offer.get(), day);
        if (refused.isPresent()) {
            player.displayClientMessage(Component.translatable("citymustgrow.quest.refused."
                    + refused.get().name().toLowerCase(java.util.Locale.ROOT), QuestLog.MOST_ACTIVE), true);
            return false;
        }
        var quest = log.accept(player.getUUID(), offer.get(), day, plan(village, offer.get()).days());
        data(level).setDirty();
        player.displayClientMessage(Component.translatable("citymustgrow.quest.accepted",
                VillagerSocial.spoken(plan(village, quest.offer()).title()).component(Spoken::plainJob)), true);
        return true;
    }

    /** {@code player} asks {@code person} about mission {@code id}: what they say, if a step waited on them. */
    public Optional<Line> ask(ServerPlayer player, ServerLevel level, Village village, InhabitantId person, long id) {
        lapse(level);
        var log = data(level).log();
        var talked = log.talk(player.getUUID(), id, person, quest -> plan(village, quest.offer()));
        talked.ifPresent(found -> data(level).setDirty());
        return talked.map(found -> found.step().said());
    }

    /** {@code player} settles mission {@code id} by {@code choice} with {@code at}; what the giver says to it. */
    public Optional<Line> choose(ServerPlayer player, ServerLevel level, Village village, InhabitantId at, long id, String choice) {
        lapse(level);
        var quest = data(level).log().find(id).filter(found -> found.village().equals(village.id()));
        if (quest.isEmpty()) {
            return Optional.empty();
        }
        var plan = plan(village, quest.get().offer());
        var settled = data(level).log().choose(player.getUUID(), id, choice, at, plan, today(level));
        settled.ifPresent(done -> {
            apply(player, level, village, done.quest(), done.choice().effects());
            data(level).setDirty();
            com.devscafe.citymustgrow.common.sheet.Sheets.practise(player, com.devscafe.citymustgrow.core.progression.Practice.QUEST_DONE, 1);
        });
        return settled.map(done -> done.choice().reply());
    }

    /** {@code player} gives mission {@code id} up: it costs them with its giver, and some honesty. */
    public boolean abandon(ServerPlayer player, ServerLevel level, long id) {
        var given = data(level).log().abandon(player.getUUID(), id, today(level));
        given.ifPresent(quest -> {
            villages(level).find(quest.village()).ifPresent(village -> apply(player, level, village, quest, List.of(
                    new Effect.Relation(QuestOffer.GIVER, ABANDONED), new Effect.Shown(Conduct.Event.QUEST_ABANDONED))));
            data(level).setDirty();
        });
        return given.isPresent();
    }

    /** What settling does: relations with the parts played, what the player showed, the treasury's emeralds. */
    void apply(ServerPlayer player, ServerLevel level, Village village, Quest quest, List<Effect> effects) {
        SocialSavedData social = VillagerSocial.social(level);
        var acquaintances = social.of(village.id());
        for (var effect : effects) {
            switch (effect) {
                case Effect.Relation relation -> Optional.ofNullable(quest.roles().get(relation.role()))
                        .ifPresent(person -> acquaintances.moved(person, player.getUUID(), relation.delta()));
                case Effect.Shown shown -> social.showed(player.getUUID(), shown.event());
                case Effect.Emeralds emeralds -> pay(player, level, village, emeralds.count());
                case Effect.Settled settled -> { }
            }
        }
        social.setDirty();
    }

    private static void pay(ServerPlayer player, ServerLevel level, Village village, int count) {
        long paid = village.stockpile().withdrawUpTo(EMERALD, count);
        if (paid <= 0) {
            return;
        }
        villages(level).save(village);
        var emeralds = new ItemStack(Items.EMERALD, (int) paid);
        if (!player.getInventory().add(emeralds)) {
            player.drop(emeralds, false);
        }
    }

    /**
     * Fails the missions past their days, and those that can no longer be done: their village is
     * gone, or one of their people is no longer of it.
     */
    public void lapse(ServerLevel level) {
        var data = data(level);
        var failed = data.log().lapse(today(level), quest -> villages(level).find(quest.village())
                .filter(village -> quest.roles().values().stream()
                        .allMatch(person -> village.census().find(person).filter(Inhabitant::living).isPresent()))
                .isPresent());
        if (!failed.isEmpty()) {
            data.setDirty();
            failed.forEach(quest -> Optional.ofNullable(level.getServer().getPlayerList().getPlayer(quest.player()))
                    .ifPresent(player -> player.displayClientMessage(Component.translatable("citymustgrow.quest.failed"), false)));
        }
    }

    /** The board's list: what {@code village} offers. */
    public QuestList boardList(ServerLevel level, Village village) {
        return new QuestList(QuestList.Kind.BOARD, village.name(),
                board(level, village).stream().map(offer -> offered(village, offer)).toList());
    }

    /** The journal of {@code player}: their missions, the newest first. */
    public QuestList journal(ServerPlayer player, ServerLevel level) {
        lapse(level);
        long day = today(level);
        var views = new ArrayList<QuestView>();
        for (var quest : data(level).log().of(player.getUUID())) {
            villages(level).find(quest.village()).filter(village -> sources.containsKey(quest.source()))
                    .ifPresent(village -> views.add(view(village, quest, plan(village, quest.offer()), Optional.empty(), day)));
        }
        return new QuestList(QuestList.Kind.JOURNAL, "", views);
    }

    private QuestView offered(Village village, QuestOffer offer) {
        var plan = plan(village, offer);
        var steps = plan.steps().stream().map(step -> new QuestView.Step(spoken(step.hint()), false, step.required(), false)).toList();
        return new QuestView(0, offer.origin(), spoken(plan.title()), spoken(plan.pitch()), village.name(), name(village, offer.giver()),
                steps, List.of(), plan.days(), QuestView.State.OFFERED, QuestView.NOTHING);
    }

    /** A mission taken; the choices only once ripe, and on a card only at the giver's. */
    private QuestView view(Village village, Quest quest, QuestPlan plan, Optional<InhabitantId> card, long day) {
        var steps = IntStream.range(0, plan.steps().size()).mapToObj(index -> {
            var step = plan.steps().get(index);
            boolean here = card.filter(person -> person.equals(quest.roles().get(step.role()))).isPresent();
            return new QuestView.Step(spoken(step.hint()), quest.done(index), step.required(), here);
        }).toList();
        boolean settleHere = quest.active() && QuestLog.ripe(quest, plan) && card.map(quest.giver()::equals).orElse(true);
        var choices = settleHere ? plan.choices().stream()
                .map(choice -> new QuestView.Choice(choice.key(), spoken(choice.label()))).toList() : List.<QuestView.Choice>of();
        var outcome = plan.choices().stream().filter(choice -> choice.key().equals(quest.outcome())).findFirst()
                .map(choice -> spoken(choice.label())).orElse(QuestView.NOTHING);
        var state = switch (quest.state()) {
            case ACTIVE -> QuestView.State.ACTIVE;
            case DONE -> QuestView.State.DONE;
            case FAILED -> QuestView.State.FAILED;
        };
        return new QuestView(quest.id(), quest.origin(), spoken(plan.title()), spoken(plan.pitch()), village.name(),
                name(village, quest.giver()), steps, choices, (int) Math.min(Integer.MAX_VALUE, quest.daysLeft(day)), state, outcome);
    }

    private static String name(Village village, InhabitantId person) {
        return village.census().find(person).map(Inhabitant::fullName).orElse("");
    }

    private static Spoken spoken(Line line) {
        return VillagerSocial.spoken(line);
    }
}
