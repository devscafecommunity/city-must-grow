package com.devscafe.citymustgrow.common.apprentice;

import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.forge.Station;
import com.devscafe.citymustgrow.common.forge.Stations;
import com.devscafe.citymustgrow.common.guide.GuideBookItem;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships;
import com.devscafe.citymustgrow.core.apprentice.Chapter;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.CraftEvent;
import com.devscafe.citymustgrow.core.apprentice.Ledger;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.Scales;
import com.devscafe.citymustgrow.core.apprentice.SmithsCraft;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Apprenticeships in the world (decision aprendizes): the players' ledgers, the masters' answers,
 * and what the crafts report. The rules are {@link Apprenticeships}; here they meet the save, the
 * player's hands and the words shown. Every method takes plain facts about the master (who, of
 * which village and trade), so the card, a command and a GameTest call the same ones.
 */
public final class Apprentices {

    /** Whether apprenticeships run (the {@code APPRENTICESHIPS} switch); the forge works for anyone either way. */
    private static volatile BooleanSupplier enabled = () -> true;

    private Apprentices() {
    }

    /** Sets what switches apprenticeships; answers with what did before (a test puts it back). */
    public static BooleanSupplier enabledBy(BooleanSupplier on) {
        var before = enabled;
        enabled = on;
        return before;
    }

    public static boolean enabled() {
        return enabled.getAsBoolean();
    }

    /** Has the forge report what players do at its stations. */
    public static void watchTheForge() {
        Stations.watch(new Stations.Watch() {
            @Override
            public void done(ServerPlayer player, Station station, Stations.Step step, ItemStack piece) {
                raise(player, forged(player, station, step, piece));
            }

            @Override
            public void burnt(ServerPlayer player) {
                raise(player, CraftEvent.of(CraftEvent.FORGE).with("step", "burnt").with("done", "true"));
            }

            @Override
            public void assembled(ServerPlayer player, ItemStack weapon) {
                WeaponItem.recipe(weapon).ifPresent(recipe -> raise(player, weapon(CraftEvent.of(CraftEvent.FORGE)
                        .with("station", Station.BENCH.path()).with("step", "assemble").with("done", "true"), recipe, player)));
            }
        });
    }

    public static ApprenticeSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(ApprenticeSavedData.TYPE);
    }

    public static Ledger ledger(ServerLevel level, UUID player) {
        return data(level).ledger(player);
    }

    /** The rank {@code player} holds in {@code craft}; none with apprenticeships switched off. */
    public static Rank rank(ServerPlayer player, String craft) {
        return enabled() ? ledger(player.level(), player.getUUID()).rank(craft) : Rank.NONE;
    }

    /** The crafts {@code player} has a rank in, each with the rank's place (1 apprentice to 3 master): the sheet's titles. */
    public static java.util.Map<String, Integer> ranks(ServerPlayer player) {
        var ranks = new java.util.TreeMap<String, Integer>();
        if (enabled()) {
            ledger(player.level(), player.getUUID()).ranks().forEach((craft, rank) -> ranks.put(craft, rank.ordinal()));
        }
        return ranks;
    }

    /** The craft {@code player} is bound to, if its path is still shipped. */
    public static Optional<Craft> craftOf(ServerPlayer player) {
        return ledger(player.level(), player.getUUID()).current().flatMap(now -> Crafts.craft(now.craft()));
    }

    /** What the forge saw, as the rules read it. */
    static CraftEvent forged(ServerPlayer player, Station station, Stations.Step step, ItemStack piece) {
        String message = step.message().startsWith("citymustgrow.forge.") ? step.message().substring("citymustgrow.forge.".length()) : step.message();
        String name = ForgeSteps.step(message);
        var event = CraftEvent.of(CraftEvent.FORGE).with("station", station.path()).with("step", name)
                .with("done", Boolean.toString(step.done() || name.equals("quench") || name.equals("grind") || name.equals("take")))
                .with("tongs", MetalItem.tongs(player).isEmpty() ? 0 : 1);
        if (name.equals("take")) {
            event = event.with("band", message.substring(message.indexOf('.') + 1));
        }
        var record = MetalItem.piece(piece);
        if (record == null) {
            return event;
        }
        var work = record.work();
        var known = Armouries.current().part(record.part());
        event = event.with("part", record.part()).with("material", record.material()).with("quench", work.quench().key())
                .with("edge", com.devscafe.citymustgrow.common.forge.ForgeRules.current().edge(work.grinding()).key())
                .with("slot", known.map(part -> part.slot().key()).orElse(""))
                .with("cold_blows", work.coldBlows()).with("hot_blows", work.hotBlows()).with("grinding", work.grinding())
                .with(Scales.QUALITY, Math.max(0, Forging.LADDER.indexOf(record.quality())));
        int metal = Scales.METALS.indexOf(record.material());
        return metal < 0 ? event : event.with(Scales.METAL, metal);
    }

    /** A weapon's family, metal, make and whether {@code player} made it, added to {@code event}. */
    static CraftEvent weapon(CraftEvent event, WeaponRecipe recipe, ServerPlayer player) {
        event = event.with("family", recipe.family()).with("material", recipe.material())
                .with(Scales.QUALITY, Math.max(0, Forging.LADDER.indexOf(recipe.quality())))
                .with("own", recipe.maker().equals(player.getGameProfile().name()) ? 1 : 0);
        int metal = Scales.METALS.indexOf(recipe.material());
        return metal < 0 ? event : event.with(Scales.METAL, metal);
    }

    /** The words of one of a craft's lines, as the master says them. */
    public static Component said(Craft craft, String rest) {
        return Component.translatable(craft.key(rest));
    }

    private static void tell(ServerPlayer player, Component words) {
        player.sendSystemMessage(words);
    }

    /**
     * Counts {@code done} toward {@code player}'s chapter: a goal met is said above the hotbar, a
     * remark is the master's line, and with all met the player is sent back to the master.
     */
    public static Apprenticeships.Progress raise(ServerPlayer player, CraftEvent done) {
        var level = player.level();
        var data = data(level);
        var before = data.ledger(player.getUUID());
        var craft = enabled() ? before.current().flatMap(now -> Crafts.craft(now.craft())) : Optional.<Craft>empty();
        if (craft.isEmpty()) {
            return new Apprenticeships.Progress(before, java.util.List.of(), java.util.List.of(), false);
        }
        var chapter = Apprenticeships.chapter(craft.get(), before.current().get());
        var progress = Apprenticeships.record(before, craft.get(), done);
        if (!progress.moved(before)) {
            return progress;
        }
        data.put(player.getUUID(), progress.ledger());
        for (var goal : progress.met()) {
            int count = Apprenticeships.goals(craft.get(), before.current().get()).stream().filter(each -> each.id().equals(goal))
                    .mapToInt(com.devscafe.citymustgrow.core.apprentice.Goal::count).findFirst().orElse(1);
            player.displayClientMessage(Component.translatable("citymustgrow.apprentice.goal_met",
                    Component.translatable(craft.get().key(chapter.id() + ".goal." + goal), count, count)).withStyle(ChatFormatting.GREEN), true);
        }
        for (var remark : progress.remarks()) {
            tell(player, said(craft.get(), chapter.id() + ".remark." + remark));
        }
        if (progress.ready() && !progress.met().isEmpty()) {
            tell(player, Component.translatable("citymustgrow.apprentice.ready").withStyle(ChatFormatting.GOLD));
        }
        return progress;
    }

    /** The trade of a person, as a craft names it ({@code minecraft:weaponsmith}). */
    public static String profession(com.devscafe.citymustgrow.common.actor.Actor person) {
        return person.getVillagerData().profession().unwrapKey().map(key -> key.identifier().toString()).orElse("");
    }

    /** The craft {@code person} can teach, if any path names its trade. */
    public static Optional<Craft> taughtBy(com.devscafe.citymustgrow.common.actor.Actor person) {
        return person.townsfolk() ? Crafts.taughtBy(profession(person)) : Optional.empty();
    }

    /**
     * {@code player} asks {@code master} (of {@code village}, with {@code standing} there) to be
     * taken on in {@code craft}; {@code masterGone} says whether the master the player is bound to
     * is dead, gone or of another trade. Taken on for the first time, the master hands the craft's
     * book over; the answer's line is told to the player either way.
     */
    public static Apprenticeships.Answer ask(ServerPlayer player, Craft craft, String master, String village, int standing,
                                             boolean masterGone) {
        var level = player.level();
        var data = data(level);
        var before = data.ledger(player.getUUID());
        if (!enabled()) {
            tell(player, Component.translatable("citymustgrow.apprentice.off"));
            return new Apprenticeships.Answer(Apprenticeships.Verdict.UNWELCOME, before, "citymustgrow.apprentice.off");
        }
        var answer = Apprenticeships.ask(before, craft, master, village, Quests.today(level), standing, masterGone);
        data.put(player.getUUID(), answer.ledger());
        tell(player, Component.translatable(answer.line()));
        if (answer.verdict() == Apprenticeships.Verdict.TAKEN_ON) {
            if (!craft.book().isEmpty()) {
                var book = GuideBookItem.stack(craft.book());
                tell(player, Component.translatable("citymustgrow.apprentice.book_given", book.getHoverName()).withStyle(ChatFormatting.GRAY));
                player.getInventory().placeItemBackInInventory(book);
            }
        }
        if (answer.verdict().taken()) {
            tell(player, said(craft, Apprenticeships.chapter(craft, answer.ledger().current().get()).id() + ".brief"));
        }
        return answer;
    }

    /** What showing a weapon came to: whether it was a weapon, whether it was taken, and what the master remarked. */
    public record Shown(boolean weapon, boolean taken, java.util.List<String> remarks) {
    }

    /**
     * {@code player} hands the weapon in their main hand over ({@code to}: {@code master},
     * {@code armoury}): it is taken only when it counts for the chapter; one that does not may still
     * draw a remark (the masterpiece judged and handed back).
     */
    public static Shown showing(ServerPlayer player, String to) {
        var held = player.getMainHandItem();
        var recipe = WeaponItem.recipe(held);
        if (recipe.isEmpty()) {
            return new Shown(false, false, java.util.List.of());
        }
        var before = ledger(player.level(), player.getUUID());
        var progress = raise(player, weapon(CraftEvent.of(CraftEvent.DELIVER).with("to", to), recipe.get(), player));
        boolean counted = made(progress.ledger()) > made(before);
        if (counted) {
            held.shrink(1);
        }
        return new Shown(true, counted, progress.remarks());
    }

    /** {@link #showing}, as whether the weapon was taken. */
    public static boolean show(ServerPlayer player, String to) {
        return showing(player, to).taken();
    }

    /**
     * {@code player} leaves the weapon in their main hand at {@code village}'s armoury, where the
     * garrison is armed from: taken only when the chapter asks for it. Returns whether it was.
     */
    public static boolean leaveAtTheArmoury(ServerPlayer player, com.devscafe.citymustgrow.core.village.VillageId village) {
        var recipe = WeaponItem.recipe(player.getMainHandItem());
        if (recipe.isEmpty() || !show(player, "armoury")) {
            return false;
        }
        com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(player.level()).deliver(village, recipe.get());
        return true;
    }

    private static int made(Ledger ledger) {
        return ledger.current().map(now -> now.progress().values().stream().mapToInt(Integer::intValue).sum()).orElse(0);
    }

    /**
     * {@code player} reports to the master: a chapter with every goal met ends ({@code choice}
     * settles one with a choice), its reward is paid and the next is told; otherwise the master says
     * what is still to do. The world's side of a reward that is not the player's (standing, conduct)
     * is the caller's, from the answer.
     */
    public static Apprenticeships.Reported report(ServerPlayer player, Craft craft, String choice) {
        return report(player, craft, choice, owed -> owed);
    }

    /**
     * The same, the chapter's emeralds coming out of {@code treasury} (the master's village's): it is
     * asked for what the chapter gives and answers with what it could pay. What a way of settling
     * the chapter gives beyond that (the traveller's gold) is not the village's and is paid whole.
     */
    public static Apprenticeships.Reported report(ServerPlayer player, Craft craft, String choice,
                                                  java.util.function.IntUnaryOperator treasury) {
        var level = player.level();
        var data = data(level);
        var before = data.ledger(player.getUUID());
        if (!enabled()) {
            return new Apprenticeships.Reported(Apprenticeships.Report.NOTHING, before, Optional.empty(), Optional.empty(), Optional.empty());
        }
        long today = Quests.today(level);
        if (Apprenticeships.late(before, craft, today)) {
            data.put(player.getUUID(), Apprenticeships.again(before, craft, today));
            tell(player, said(craft, "late"));
            return new Apprenticeships.Reported(Apprenticeships.Report.NOT_YET, data.ledger(player.getUUID()), Optional.empty(),
                    Optional.empty(), Optional.empty());
        }
        var reported = Apprenticeships.report(before, craft, today, choice);
        data.put(player.getUUID(), reported.ledger());
        switch (reported.report()) {
            case NOT_YET -> tell(player, said(craft, "not_yet"));
            case CHOOSE -> tell(player, said(craft, Apprenticeships.chapter(craft, before.current().get()).id() + ".choose"));
            case NEXT, MASTERED -> {
                var ended = reported.ended().get();
                reported.option().ifPresent(option -> tell(player, said(craft, ended.id() + ".chose." + option.id())));
                tell(player, said(craft, ended.id() + ".done"));
                pay(player, ended.reward(), reported.option(), treasury);
                reported.rank().ifPresent(rank -> {
                    var gained = Component.translatable("citymustgrow.apprentice.rank_gained",
                            Component.translatable("citymustgrow.apprentice.rank." + rank.key()), said(craft, "name")).withStyle(ChatFormatting.GOLD);
                    tell(player, gained);
                    player.displayClientMessage(gained, true);
                });
                reported.ledger().current().ifPresent(now -> tell(player, said(craft, Apprenticeships.chapter(craft, now).id() + ".brief")));
            }
            default -> { }
        }
        return reported;
    }

    private static void pay(ServerPlayer player, Chapter.Reward reward, Optional<Chapter.Option> option,
                            java.util.function.IntUnaryOperator treasury) {
        int owed = reward.emeralds();
        int emeralds = (owed > 0 ? Math.clamp(treasury.applyAsInt(owed), 0, owed) : 0) + option.map(Chapter.Option::emeralds).orElse(0);
        if (emeralds > 0) {
            player.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, emeralds));
        }
        reward.items().forEach((id, count) -> {
            var item = BuiltInRegistries.ITEM.getOptional(Identifier.tryParse(id.toLowerCase(Locale.ROOT)));
            item.ifPresent(found -> player.getInventory().placeItemBackInInventory(new ItemStack(found, count)));
        });
    }

    /** {@code player} leaves the master; the master's parting line is told. Returns whether there was one to leave. */
    public static boolean abandon(ServerPlayer player) {
        var level = player.level();
        var data = data(level);
        var before = data.ledger(player.getUUID());
        var craft = before.current().flatMap(now -> Crafts.craft(now.craft()));
        if (craft.isEmpty()) {
            if (before.bound()) {
                // A path no data pack ships any more binds nobody.
                data.put(player.getUUID(), new Ledger(Optional.empty(), before.ranks(), before.freeFrom()));
            }
            return false;
        }
        data.put(player.getUUID(), Apprenticeships.abandon(before, craft.get(), Quests.today(level)));
        tell(player, said(craft.get(), "abandon"));
        return true;
    }

    /**
     * The day's look at {@code player}'s apprenticeship: a chapter whose days ran out begins again,
     * and the player is told. Returns whether it did.
     */
    public static boolean daily(ServerPlayer player) {
        if (!enabled()) {
            return false;
        }
        var data = data(player.level());
        var before = data.ledger(player.getUUID());
        var craft = before.current().flatMap(now -> Crafts.craft(now.craft()));
        long today = Quests.today(player.level());
        if (craft.isEmpty() || !Apprenticeships.late(before, craft.get(), today)) {
            return false;
        }
        data.put(player.getUUID(), Apprenticeships.again(before, craft.get(), today));
        tell(player, Component.translatable("citymustgrow.apprentice.late").withStyle(ChatFormatting.RED));
        tell(player, said(craft.get(), "late"));
        return true;
    }

    /** Has {@code player}'s chapter done its other way, when the world lacks what it needs. */
    public static void without(ServerPlayer player, Craft craft) {
        var data = data(player.level());
        var before = data.ledger(player.getUUID());
        var after = Apprenticeships.without(before, craft);
        if (!after.equals(before)) {
            data.put(player.getUUID(), after);
            tell(player, said(craft, Apprenticeships.chapter(craft, after.current().get()).id() + ".otherwise"));
        }
    }

    /** The quality the fittings come to at {@code player}'s bench: the smith's rank's (decision aprendizes). */
    public static Rank smith(ServerPlayer player) {
        return rank(player, SmithsCraft.ID);
    }
}
