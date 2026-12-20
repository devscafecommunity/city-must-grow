package com.devscafe.citymustgrow.common.quest;

import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.social.SocialSavedData;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.quest.Deed;
import com.devscafe.citymustgrow.core.quest.Effect;
import com.devscafe.citymustgrow.core.quest.Errands;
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

    /** Every source of missions, in the order the board reads them: the people's, then the errands (decision missoes §11). */
    public static final List<QuestSource> SOURCES = java.util.stream.Stream.concat(
            java.util.stream.Stream.<QuestSource>of(new RivalsSource(), new RumourSource()), Errands.sources().stream()).toList();
    /** The plan of a mission whose village is not in the level asked about: nothing to do there. */
    private static final QuestPlan NOTHING_HERE = new QuestPlan(Line.of(""), Line.of(""), List.of(),
            List.of(new QuestPlan.Choice("", Line.of(""), Line.of(""), List.of())), 1);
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
        return QuestBoard.offers(SOURCES, context(level, village), data(level).log());
    }

    /** What {@code village} holds for missions today: its grown people, where it stands, the leads round it. */
    private static QuestContext context(ServerLevel level, Village village) {
        long day = today(level);
        return new QuestContext(village.id(), QuestContext.grown(village.census().livingPeople(), day), day,
                QuestLeads.center(village), QuestLeads.of(level, village));
    }

    /**
     * Every mission the source {@code source} would offer in {@code village} today, whether or not
     * the board picked it (none of a problem being done or resting): for the debug command and the
     * GameTests, which need one kind of errand at hand.
     */
    public List<QuestOffer> offers(ServerLevel level, Village village, String source) {
        return offers(level, village, source, List.of());
    }

    /** As {@link #offers(ServerLevel, Village, String)}, with {@code more} leads after the world's own (the debug command's). */
    public List<QuestOffer> offers(ServerLevel level, Village village, String source, List<com.devscafe.citymustgrow.core.quest.Lead> more) {
        var log = data(level).log();
        long day = today(level);
        var world = context(level, village);
        var leads = new ArrayList<>(world.leads());
        leads.addAll(more);
        var context = new QuestContext(world.village(), world.people(), world.day(), world.center(), leads);
        return Optional.ofNullable(sources.get(source)).stream()
                .flatMap(found -> found.offers(context, com.devscafe.citymustgrow.core.kernel.SimRandom.seeded(day)).stream())
                .filter(offer -> log.open(offer.origin(), day)).toList();
    }

    /** The plan of a mission of {@code village}: its source's, with the census's names. */
    QuestPlan plan(Village village, QuestOffer offer) {
        Function<InhabitantId, String> names = id -> village.census().find(id).map(Inhabitant::fullName).orElse("?");
        return sources.get(offer.source()).plan(offer, names);
    }

    /** The plan of {@code quest}, if its village is of {@code level}. */
    Optional<QuestPlan> plan(ServerLevel level, Quest quest) {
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
        return offer.isPresent() && take(player, level, village, offer.get());
    }

    /** {@code player} takes {@code offer} of {@code village}, wherever it was found. Whether taken. */
    public boolean take(ServerPlayer player, ServerLevel level, Village village, QuestOffer offer) {
        if (!sources.containsKey(offer.source())) {
            return false;
        }
        var log = data(level).log();
        long day = today(level);
        var refused = log.refusal(player.getUUID(), offer, day);
        if (refused.isPresent()) {
            player.displayClientMessage(Component.translatable("citymustgrow.quest.refused."
                    + refused.get().name().toLowerCase(java.util.Locale.ROOT), QuestLog.MOST_ACTIVE), true);
            return false;
        }
        var quest = log.accept(player.getUUID(), offer, day, plan(village, offer).days());
        data(level).setDirty();
        apply(player, level, village, quest, plan(village, quest.offer()).given());
        player.displayClientMessage(Component.translatable("citymustgrow.quest.accepted",
                VillagerSocial.spoken(plan(village, quest.offer()).title()).component(Spoken::plainJob)), true);
        return true;
    }

    /** {@code player} asks {@code person} about mission {@code id}: what they say, if a step waited on them. */
    public Optional<Line> ask(ServerPlayer player, ServerLevel level, Village village, InhabitantId person, long id) {
        lapse(level);
        var log = data(level).log();
        var lacking = Bringing.lacking(player, level, village, log, id, person, quest -> plan(village, quest.offer()));
        if (lacking.isPresent()) {
            return lacking;
        }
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
                case Effect.Practise practise -> com.devscafe.citymustgrow.common.sheet.Sheets.practise(player, practise.practice(),
                        practise.units());
                case Effect.Loot loot -> QuestRewards.loot(player, level, loot.table());
                case Effect.Stock stock -> QuestRewards.store(level, village, stock.resource(), stock.amount());
                case Effect.Chronicled chronicled -> QuestRewards.chronicle(level, village, chronicled.key());
                case Effect.Letter letter -> QuestRewards.letter(player, village, quest, letter.place());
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
        var failed = data.log().lapse(today(level), quest -> anywhere(level, quest.village())
                .filter(village -> quest.roles().values().stream()
                        .allMatch(person -> village.census().find(person).filter(Inhabitant::living).isPresent()))
                .filter(village -> plan(level, quest).map(plan -> QuestDeeds.possible(level, quest, plan)).orElse(true))
                .isPresent());
        if (!failed.isEmpty()) {
            data.setDirty();
            failed.forEach(quest -> Optional.ofNullable(level.getServer().getPlayerList().getPlayer(quest.player()))
                    .ifPresent(player -> player.displayClientMessage(Component.translatable("citymustgrow.quest.failed"), false)));
        }
    }

    /**
     * {@code player} did {@code deed} out in the world: the steps of their missions in villages of
     * {@code level} it moves on, each told to them; a letter delivered is handed over.
     */
    public void advance(ServerPlayer player, ServerLevel level, Deed deed) {
        var data = data(level);
        var moved = data.log().advance(player.getUUID(), deed, quest -> plan(level, quest).orElse(NOTHING_HERE));
        for (var step : moved) {
            var title = plan(level, step.quest()).map(QuestPlan::title).map(Quests::spoken).map(line -> line.component(Spoken::plainJob))
                    .orElse(Component.empty());
            if (step.step().objective() instanceof com.devscafe.citymustgrow.core.quest.Objective.Deliver && step.finished()) {
                QuestLetters.take(player, step.quest().id());
            }
            var giver = villages(level).find(step.quest().village()).map(village -> name(village, step.quest().giver())).orElse("");
            player.displayClientMessage(step.finished()
                    ? Component.translatable("citymustgrow.quest.deed_done", title, giver)
                    : Component.translatable("citymustgrow.quest.progress", title, step.quest().tally(step.index()),
                            step.step().objective().needed()), !step.finished());
        }
        if (!moved.isEmpty()) {
            data.setDirty();
        }
    }

    /**
     * The village {@code id} in whichever level of the server holds it: a mission looked at from
     * another dimension (the journal opened in the Nether) must not take its village for gone.
     */
    private static Optional<Village> anywhere(ServerLevel level, com.devscafe.citymustgrow.core.village.VillageId id) {
        return java.util.stream.StreamSupport.stream(level.getServer().getAllLevels().spliterator(), false)
                .map(each -> villages(each).find(id)).flatMap(Optional::stream).findFirst();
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
            return new QuestView.Step(spoken(step.hintAt(quest.tally(index))), quest.done(index), step.required(), here);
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

    static String name(Village village, InhabitantId person) {
        return village.census().find(person).map(Inhabitant::fullName).orElse("");
    }

    private static Spoken spoken(Line line) {
        return VillagerSocial.spoken(line);
    }
}
