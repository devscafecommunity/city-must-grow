package com.devscafe.citymustgrow.common.apprentice;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeship;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships;
import com.devscafe.citymustgrow.core.apprentice.Chapter;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.CraftEvent;
import com.devscafe.citymustgrow.core.apprentice.Goal;
import com.devscafe.citymustgrow.core.apprentice.Ledger;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.devscafe.citymustgrow.protocol.QuestView;
import com.devscafe.citymustgrow.protocol.Spoken;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.stream.StreamSupport;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Apprenticeships on the screens that already show missions (decision aprendizes): a master's card
 * offers the craft on its missions' tab and, to the master's own apprentice, shows the chapter with
 * what may be done about it (report, show a weapon, hear it again, leave) as the choices a mission
 * has; the journal lists the chapter's goals as they stand and the whole path. They travel as
 * {@link QuestView}s and come back as {@link QuestAct}s, so no screen and no payload is new; the ids
 * below zero tell them from the missions'.
 *
 * <p>A master is known by the census ({@link InhabitantId} and {@link VillageId}), not by a body:
 * one who is merely far away is not gone.
 */
public final class ApprenticeCards {

    /** The chapter being done, as a mission's id. */
    public static final long CHAPTER = -7001;
    /** The whole path, in the journal. */
    public static final long PATH = -7002;
    /** A word with a master of another village that the chapter asks for. */
    public static final long OTHER_MASTER = -7003;
    /** The craft's book bought again by someone who lost theirs. */
    public static final long BOOK = -7004;
    /** The village's armoury, buying a ranked smith's work. */
    public static final long ARMOURY = -7005;
    private static final com.devscafe.citymustgrow.api.ResourceId EMERALD = com.devscafe.citymustgrow.api.ResourceId.parse("emerald");
    /** What an offer to be taken on is taken by: this and the craft's id. */
    public static final String ORIGIN = "apprentice:";
    /** A chapter with no days to keep, as a mission's days. */
    public static final int NO_HURRY = -1;
    /** Ticks between two looks at the players' deadlines. */
    public static final int LOOK_TICKS = 200;

    private static final String ACT = "citymustgrow.apprentice.act.";
    private static final String OPTION = "choose:";
    /** Who was asked whether they really mean to leave. */
    private static final Set<ServerPlayer> LEAVING = Collections.newSetFromMap(new WeakHashMap<>());

    private ApprenticeCards() {
    }

    private static Spoken spoken(String key, long... numbers) {
        var parts = new ArrayList<Spoken.Part>();
        for (long number : numbers) {
            parts.add(new Spoken.Part(Spoken.Kind.NUMBER, "", number));
        }
        return new Spoken(key, "", parts);
    }

    private static QuestView.Choice act(String name) {
        return new QuestView.Choice(name, spoken(ACT + name));
    }

    private static Optional<Village> anywhere(MinecraftServer server, String village) {
        try {
            var id = new VillageId(UUID.fromString(village));
            return StreamSupport.stream(server.getAllLevels().spliterator(), false)
                    .map(level -> level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).find(id))
                    .flatMap(Optional::stream).findFirst();
        } catch (IllegalArgumentException unreadable) {
            return Optional.empty();
        }
    }

    /**
     * Whether the master of {@code now} is gone: the village lost, the person dead or left, or (seen
     * in the world) no longer of the craft's trade. Far away is not gone.
     */
    public static boolean masterGone(MinecraftServer server, Apprenticeship now, Craft craft) {
        var village = anywhere(server, now.village());
        if (village.isEmpty()) {
            return true;
        }
        Optional<Inhabitant> master;
        try {
            master = village.get().census().find(new InhabitantId(UUID.fromString(now.master())));
        } catch (IllegalArgumentException unreadable) {
            return true;
        }
        if (master.isEmpty() || !master.get().ofTheVillage()) {
            return true;
        }
        for (var level : server.getAllLevels()) {
            var body = master.get().body().map(level::getEntity).orElse(null);
            if (body instanceof Actor actor && actor.isAlive() && actor.townsfolk()) {
                return !Apprentices.profession(actor).equals(craft.profession());
            }
        }
        return false;
    }

    /** Whether the world has a village other than {@code home}: where a master of another village could be. */
    public static boolean anotherVillage(MinecraftServer server, String home) {
        return StreamSupport.stream(server.getAllLevels().spliterator(), false)
                .flatMap(level -> level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream())
                .anyMatch(village -> !village.id().value().toString().equals(home));
    }

    /** Sends a chapter that needs another village down its other way where the world has none. */
    private static void mindTheRoad(ServerPlayer player, Craft craft) {
        var now = Apprentices.ledger(player.level(), player.getUUID()).current();
        if (now.isPresent() && !now.get().without() && Apprenticeships.chapter(craft, now.get()).needs().equals(Chapter.OTHER_MASTER)
                && !anotherVillage(player.level().getServer(), now.get().village())) {
            Apprentices.without(player, craft);
        }
    }

    private static boolean asks(Craft craft, Apprenticeship now, String event, String word, String value) {
        return Apprenticeships.goals(craft, now).stream().anyMatch(goal -> goal.event().equals(event)
                && value.equals(goal.is().get(word)) && now.progress(goal.id()) < goal.count());
    }

    private static List<QuestView.Step> steps(Craft craft, Apprenticeship now, boolean here) {
        var chapter = Apprenticeships.chapter(craft, now);
        var steps = new ArrayList<QuestView.Step>();
        for (Goal goal : Apprenticeships.goals(craft, now)) {
            steps.add(new QuestView.Step(spoken(craft.key(chapter.id() + ".goal." + goal.id()), now.progress(goal.id()), goal.count()),
                    now.progress(goal.id()) >= goal.count(), true, here && goal.event().equals(CraftEvent.TALK)));
        }
        return steps;
    }

    private static int daysLeft(Craft craft, Apprenticeship now, long today) {
        int days = Apprenticeships.chapter(craft, now).days();
        return days <= 0 ? NO_HURRY : (int) Math.max(0, now.chapterSince() + days - today);
    }

    private static String masterName(MinecraftServer server, Apprenticeship now) {
        try {
            var id = new InhabitantId(UUID.fromString(now.master()));
            return anywhere(server, now.village()).flatMap(village -> village.census().find(id)).map(Inhabitant::fullName).orElse("");
        } catch (IllegalArgumentException unreadable) {
            return "";
        }
    }

    private static QuestView chapter(MinecraftServer server, Craft craft, Apprenticeship now, List<QuestView.Choice> choices, long today) {
        var chapter = Apprenticeships.chapter(craft, now);
        return new QuestView(CHAPTER, ORIGIN + craft.id(), spoken(craft.key(chapter.id() + ".title")),
                spoken(craft.key(chapter.id() + (now.without() ? ".otherwise" : ".brief"))),
                anywhere(server, now.village()).map(Village::name).orElse(""), masterName(server, now), steps(craft, now, false), choices,
                daysLeft(craft, now, today), QuestView.State.ACTIVE, QuestView.NOTHING);
    }

    /** What may be done about the chapter at the master's, as a mission's choices. */
    private static List<QuestView.Choice> choices(ServerPlayer player, Craft craft, Apprenticeship now) {
        if (LEAVING.contains(player)) {
            return List.of(act("stay"), act("abandon_sure"));
        }
        var chapter = Apprenticeships.chapter(craft, now);
        var choices = new ArrayList<QuestView.Choice>();
        if (Apprenticeships.ready(craft, now)) {
            if (chapter.choice().isPresent()) {
                chapter.choice().get().options().forEach(option -> choices.add(new QuestView.Choice(OPTION + option.id(),
                        spoken(craft.key(chapter.id() + ".choice." + option.id())))));
            } else {
                choices.add(act("report"));
            }
        }
        if (asks(craft, now, CraftEvent.DELIVER, "to", "master")) {
            choices.add(act("show"));
        }
        if (asks(craft, now, CraftEvent.DELIVER, "to", "armoury")) {
            choices.add(act("armoury"));
        }
        if (sells(player, craft)) {
            choices.add(act("sell"));
        }
        if (lacksBook(player, craft)) {
            choices.add(act("book"));
        }
        choices.add(act("hear"));
        if (!chapter.needs().isEmpty() && !now.without()) {
            choices.add(act("no_road"));
        }
        choices.add(act("abandon"));
        return choices;
    }

    /** Whether {@code player} is or was of {@code craft} and carries no copy of its book: only they are sold another. */
    public static boolean lacksBook(ServerPlayer player, Craft craft) {
        if (craft.book().isEmpty() || !Apprentices.ledger(player.level(), player.getUUID()).everOf(craft.id())) {
            return false;
        }
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (com.devscafe.citymustgrow.common.guide.GuideBookItem.book(inventory.getItem(slot)).equals(craft.book())) {
                return false;
            }
        }
        return true;
    }

    private static QuestView bookAgain(Craft craft, Village village, Inhabitant person) {
        var title = spoken("citymustgrow.guide." + craft.book() + ".title");
        return new QuestView(BOOK, ORIGIN + craft.id(), title, title, village.name(), person.fullName(), List.of(), List.of(act("book")),
                NO_HURRY, QuestView.State.ACTIVE, QuestView.NOTHING);
    }

    /** Sells {@code player} another copy of the craft's book for {@code SmithWares.GUIDE_PRICE} emeralds; whether sold. */
    private static boolean sellBook(ServerPlayer player, Craft craft) {
        int price = com.devscafe.citymustgrow.common.smith.SmithWares.GUIDE_PRICE;
        var inventory = player.getInventory();
        if (!lacksBook(player, craft) || inventory.countItem(net.minecraft.world.item.Items.EMERALD) < price) {
            return false;
        }
        int owed = price;
        for (int slot = 0; slot < inventory.getContainerSize() && owed > 0; slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(net.minecraft.world.item.Items.EMERALD)) {
                int paid = Math.min(owed, stack.getCount());
                stack.shrink(paid);
                owed -= paid;
            }
        }
        inventory.placeItemBackInInventory(com.devscafe.citymustgrow.common.guide.GuideBookItem.stack(craft.book()));
        return true;
    }

    /** Whether the armoury buys from {@code player}: a journeyman or a master of the smith's craft. */
    public static boolean sells(ServerPlayer player, Craft craft) {
        return craft.id().equals(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.ID)
                && Apprentices.rank(player, craft.id()).atLeast(com.devscafe.citymustgrow.core.apprentice.Rank.JOURNEYMAN);
    }

    private static QuestView armoury(Craft craft, Village village, Inhabitant person) {
        return new QuestView(ARMOURY, ORIGIN + craft.id(), spoken(craft.key("armoury")), spoken(craft.key("sell.offer")), village.name(),
                person.fullName(), List.of(), List.of(act("sell")), NO_HURRY, QuestView.State.ACTIVE, QuestView.NOTHING);
    }

    /**
     * The armoury of {@code village} buys the weapon in {@code player}'s main hand: only a weapon of
     * the player's own making, of common make or better, while the garrison lacks one like it or the
     * stock is short ({@code SmithOrders#wants}), and only when the village's own emeralds pay what
     * it is worth ({@code SmithsCraft#worth}). Returns the line the smith says to it ({@code sell.sold} when bought).
     */
    public static String sell(ServerPlayer player, ServerLevel level, Village village) {
        var held = player.getMainHandItem();
        var recipe = com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(held);
        int worth = recipe.filter(made -> made.maker().equals(player.getGameProfile().name()))
                .flatMap(made -> com.devscafe.citymustgrow.common.weapon.Armouries.current().family(made.family())
                        .map(family -> com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(family, made.material(), made.quality())))
                .orElse(0);
        if (worth <= 0) {
            return "sell.not_wanted";
        }
        var racks = com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(level);
        if (!com.devscafe.citymustgrow.core.weapon.SmithOrders.wants(com.devscafe.citymustgrow.common.smith.SmithWork.wanted(level, village),
                racks.weapons(village.id()), recipe.get())) {
            return "sell.no_demand";
        }
        if (!village.stockpile().tryWithdraw(EMERALD, worth)) {
            return "sell.no_coin";
        }
        level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(village);
        racks.deliver(village.id(), recipe.get());
        held.shrink(1);
        player.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, worth));
        return "sell.sold";
    }

    private static QuestView offer(Craft craft, Village village, Inhabitant person) {
        return new QuestView(0, ORIGIN + craft.id(), spoken(craft.key("path")), spoken(craft.key("offer")), village.name(),
                person.fullName(), List.of(), List.of(), NO_HURRY, QuestView.State.OFFERED, QuestView.NOTHING);
    }

    /**
     * What {@code person}'s card shows {@code player} of apprenticeships: nothing for someone who
     * teaches no craft; the chapter and what may be done about it for the master's own apprentice;
     * the word a travelling journeyman came for; to anyone else, the craft offered (taking it is
     * asking, and the master may well refuse).
     */
    public static List<QuestView> forCard(ServerPlayer player, ServerLevel level, Village village, Inhabitant person, Entity body) {
        var craft = body instanceof Actor actor ? Apprentices.taughtBy(actor) : Optional.<Craft>empty();
        if (craft.isEmpty() || !Apprentices.enabled()) {
            return List.of();
        }
        var server = level.getServer();
        var now = Apprentices.ledger(level, player.getUUID()).current();
        if (now.isPresent() && now.get().craft().equals(craft.get().id())) {
            if (now.get().master().equals(person.id().value().toString())) {
                return List.of(chapter(server, craft.get(), now.get(), choices(player, craft.get(), now.get()), Quests.today(level)));
            }
            if (!now.get().village().equals(village.id().value().toString())
                    && asks(craft.get(), now.get(), CraftEvent.TALK, "who", Chapter.OTHER_MASTER)) {
                var chapter = Apprenticeships.chapter(craft.get(), now.get());
                var word = new ArrayList<QuestView>();
                word.add(new QuestView(OTHER_MASTER, ORIGIN + craft.get().id(), spoken(craft.get().key(chapter.id() + ".title")),
                        spoken(craft.get().key(chapter.id() + ".brief")), village.name(), person.fullName(),
                        steps(craft.get(), now.get(), true), List.of(), NO_HURRY, QuestView.State.ACTIVE, QuestView.NOTHING));
                if (sells(player, craft.get())) {
                    word.add(armoury(craft.get(), village, person));
                }
                return word;
            }
        }
        var views = new ArrayList<QuestView>();
        if (!Apprentices.ledger(level, player.getUUID()).mastered(craft.get().id())) {
            views.add(offer(craft.get(), village, person));
        }
        if (sells(player, craft.get())) {
            views.add(armoury(craft.get(), village, person));
        }
        if (lacksBook(player, craft.get())) {
            views.add(bookAgain(craft.get(), village, person));
        }
        return views;
    }

    /**
     * What {@code person} says first to a smith who opens their card: a master of the craft is a
     * colleague to any of its masters, and a journeyman is greeted by the master he serves. Nobody
     * else is greeted here.
     */
    public static Optional<Line> greeting(ServerPlayer player, ServerLevel level, Inhabitant person, Entity body) {
        var craft = body instanceof Actor actor ? Apprentices.taughtBy(actor) : Optional.<Craft>empty();
        if (craft.isEmpty() || !Apprentices.enabled()) {
            return Optional.empty();
        }
        var ledger = Apprentices.ledger(level, player.getUUID());
        if (ledger.mastered(craft.get().id())) {
            return Optional.of(Line.of(craft.get().key("greet.master")));
        }
        boolean mine = ledger.current().filter(now -> now.craft().equals(craft.get().id())
                && now.master().equals(person.id().value().toString())).isPresent();
        return mine && ledger.rank(craft.get().id()) == com.devscafe.citymustgrow.core.apprentice.Rank.JOURNEYMAN
                ? Optional.of(Line.of(craft.get().key("greet.journeyman"))) : Optional.empty();
    }

    /** Whether {@code act} is about an apprenticeship rather than a mission. */
    public static boolean ours(QuestAct act) {
        return act.key().startsWith(ORIGIN) || act.quest() == CHAPTER || act.quest() == PATH || act.quest() == OTHER_MASTER
                || act.quest() == BOOK || act.quest() == ARMOURY;
    }

    private static int standing(ServerLevel level, Village village, Inhabitant person, ServerPlayer player) {
        return VillagerSocial.social(level).of(village.id()).of(person.id(), player.getUUID()).value();
    }

    private static void moved(ServerLevel level, Village village, Inhabitant person, ServerPlayer player, int delta) {
        if (delta != 0) {
            var social = VillagerSocial.social(level);
            social.of(village.id()).moved(person.id(), player.getUUID(), delta);
            social.setDirty();
        }
    }

    /** What a way of settling a chapter shows of the player: each trait moved by what the path says. */
    static void shows(ServerLevel level, ServerPlayer player, Chapter.Option option) {
        if (option.conduct().isEmpty()) {
            return;
        }
        var social = VillagerSocial.social(level);
        var before = social.conduct(player.getUUID());
        social.setConduct(player.getUUID(), new Conduct(before.generosity() + option.conduct().getOrDefault("generosity", 0),
                before.honesty() + option.conduct().getOrDefault("honesty", 0), before.mercy() + option.conduct().getOrDefault("mercy", 0),
                before.valor() + option.conduct().getOrDefault("valor", 0)));
    }

    /**
     * What {@code player} does about an apprenticeship on the card of {@code person} (whose body is
     * {@code body}): asking to be taken on, the word a journeyman travelled for, or one of the
     * chapter's choices at the master's. Returns what the person says to it; empty when the act is
     * not theirs to answer.
     */
    public static Optional<Line> act(ServerPlayer player, ServerLevel level, Village village, Inhabitant person, Entity body,
                                     QuestAct act) {
        var teaches = body instanceof Actor actor ? Apprentices.taughtBy(actor) : Optional.<Craft>empty();
        if (teaches.isEmpty()) {
            return Optional.empty();
        }
        var craft = teaches.get();
        if (!Apprentices.enabled()) {
            return Optional.of(Line.of("citymustgrow.apprentice.off"));
        }
        var server = level.getServer();
        String who = person.id().value().toString();
        var before = Apprentices.ledger(level, player.getUUID());
        if (act.action() == QuestAct.Action.ACCEPT) {
            if (!act.key().equals(ORIGIN + craft.id())) {
                return Optional.empty();
            }
            boolean gone = before.current().filter(now -> !now.master().equals(who))
                    .map(now -> masterGone(server, now, Crafts.craft(now.craft()).orElse(craft))).orElse(false);
            var answer = Apprentices.ask(player, craft, who, village.id().value().toString(), standing(level, village, person, player), gone);
            mindTheRoad(player, craft);
            return Optional.of(Line.of(answer.line()));
        }
        if (act.action() == QuestAct.Action.CHOOSE && act.key().equals("sell")) {
            LEAVING.remove(player);
            return sells(player, craft) ? Optional.of(Line.of(craft.key(sell(player, level, village)))) : Optional.empty();
        }
        if (act.action() == QuestAct.Action.CHOOSE && act.key().equals("book")) {
            LEAVING.remove(player);
            return lacksBook(player, craft) ? Optional.of(Line.of(craft.key(sellBook(player, craft) ? "book_again" : "book_poor")))
                    : Optional.empty();
        }
        var now = before.current().filter(bound -> bound.craft().equals(craft.id()));
        if (now.isEmpty()) {
            return Optional.empty();
        }
        var chapter = Apprenticeships.chapter(craft, now.get());
        if (act.action() == QuestAct.Action.ASK && act.quest() == OTHER_MASTER) {
            if (now.get().master().equals(who) || now.get().village().equals(village.id().value().toString())) {
                return Optional.empty();
            }
            Apprentices.raise(player, CraftEvent.of(CraftEvent.TALK).with("who", Chapter.OTHER_MASTER));
            return Optional.of(Line.of(craft.key(chapter.id() + "." + Chapter.OTHER_MASTER)));
        }
        if (act.action() != QuestAct.Action.CHOOSE || act.quest() != CHAPTER || !now.get().master().equals(who)) {
            return Optional.empty();
        }
        boolean leaving = LEAVING.remove(player);
        String key = act.key();
        if (key.equals("abandon")) {
            LEAVING.add(player);
            return Optional.of(Line.of(craft.key("abandon_ask")));
        }
        if (key.equals("abandon_sure")) {
            if (!leaving) {
                return Optional.empty();
            }
            Apprentices.abandon(player);
            moved(level, village, person, player, -craft.abandonStanding());
            return Optional.of(Line.of(craft.key("abandon")));
        }
        if (key.equals("stay")) {
            return Optional.of(Line.of(craft.key("stay")));
        }
        if (key.equals("hear")) {
            return Optional.of(Line.of(craft.key(chapter.id() + (now.get().without() ? ".otherwise" : ".brief"))));
        }
        if (key.equals("no_road")) {
            Apprentices.without(player, craft);
            return Optional.of(Line.of(craft.key(chapter.id() + ".otherwise")));
        }
        if (key.equals("show") || key.equals("armoury")) {
            boolean armoury = key.equals("armoury");
            var recipe = com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(player.getMainHandItem());
            var shown = Apprentices.showing(player, armoury ? "armoury" : "master");
            if (shown.taken() && armoury) {
                com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(level).deliver(village.id(), recipe.orElseThrow());
            }
            return Optional.of(Line.of(craft.key(shown.taken() ? "taken" : shown.remarks().isEmpty() ? "not_this"
                    : chapter.id() + ".remark." + shown.remarks().get(0))));
        }
        if (key.equals("report") || key.startsWith(OPTION)) {
            // The chapter's emeralds are the village's: its chest pays what it has of them.
            var reported = Apprentices.report(player, craft, key.startsWith(OPTION) ? key.substring(OPTION.length()) : "", owed -> {
                int paid = (int) village.stockpile().withdrawUpTo(EMERALD, owed);
                if (paid > 0) {
                    level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(village);
                }
                return paid;
            });
            int standing = reported.ended().map(ended -> ended.reward().standing()).orElse(0)
                    + reported.option().map(Chapter.Option::standing).orElse(0);
            moved(level, village, person, player, standing);
            reported.option().ifPresent(option -> shows(level, player, option));
            mindTheRoad(player, craft);
            return Optional.of(Line.of(switch (reported.report()) {
                case NEXT, MASTERED -> craft.key(reported.ended().orElseThrow().id()
                        + reported.option().map(option -> ".chose." + option.id()).orElse(".done"));
                case CHOOSE -> craft.key(chapter.id() + ".choose");
                default -> craft.key("not_yet");
            }));
        }
        return Optional.empty();
    }

    /** {@code player}'s apprenticeship for the journal: the chapter with its goals as they stand, then every path begun or done. */
    public static List<QuestView> journal(ServerPlayer player, ServerLevel level) {
        if (!Apprentices.enabled()) {
            return List.of();
        }
        var server = level.getServer();
        Ledger ledger = Apprentices.ledger(level, player.getUUID());
        var views = new ArrayList<QuestView>();
        var now = ledger.current();
        var bound = now.flatMap(current -> Crafts.craft(current.craft()));
        bound.ifPresent(craft -> views.add(chapter(server, craft, now.get(), List.of(), Quests.today(level))));
        ledger.ranks().forEach((id, rank) -> Crafts.craft(id).ifPresent(craft -> {
            boolean current = bound.filter(craft::equals).isPresent();
            boolean mastered = ledger.mastered(id);
            int at = current ? now.get().chapter() : mastered ? craft.chapters().size() : craft.firstOf(rank);
            var steps = new ArrayList<QuestView.Step>();
            for (int index = 0; index < craft.chapters().size(); index++) {
                steps.add(new QuestView.Step(spoken(craft.key(craft.chapters().get(index).id() + ".title")), index < at,
                        index == at && current, false));
            }
            views.add(new QuestView(PATH, ORIGIN + id, spoken(craft.key("path")), spoken("citymustgrow.apprentice.rank." + rank.key()),
                    current ? anywhere(server, now.get().village()).map(Village::name).orElse("") : "",
                    current ? masterName(server, now.get()) : "", steps, List.of(), NO_HURRY,
                    mastered ? QuestView.State.DONE : QuestView.State.ACTIVE,
                    mastered ? spoken(craft.key("name")) : QuestView.NOTHING));
        }));
        return views;
    }

    /** The server's beat: now and then, each player's deadline is looked at. */
    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % LOOK_TICKS == 0) {
            server.getPlayerList().getPlayers().forEach(Apprentices::daily);
        }
    }
}
