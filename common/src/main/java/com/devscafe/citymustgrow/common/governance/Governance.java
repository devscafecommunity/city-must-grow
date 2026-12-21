package com.devscafe.citymustgrow.common.governance;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.connection.ClientPayloads;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.core.governance.Decree;
import com.devscafe.citymustgrow.core.governance.Facts;
import com.devscafe.citymustgrow.core.governance.GovernanceSettings;
import com.devscafe.citymustgrow.core.governance.Governors;
import com.devscafe.citymustgrow.core.governance.Reign;
import com.devscafe.citymustgrow.core.governance.Reigning;
import com.devscafe.citymustgrow.core.governance.Tax;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.GovernAct;
import com.devscafe.citymustgrow.protocol.GovernPanel;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Governance in the world (decision direito-de-reinar): the Right to Rule honoured
 * ({@link RoyalFounding}), each royal village's days taken as its own days pass ({@link Reigning}),
 * what the ills do in the world (the starved laid down, a soldier who deserts, a king thrown out),
 * and the king's governance: the panel he opens with the identity tag (sneaking, in his village)
 * and what he does there ({@link GovernAct}). With the {@code governance} system or its section
 * off, no charter is honoured and no royal village takes its days.
 */
public final class Governance {

    /** How often the royal villages are looked at, in ticks. */
    static final int EVERY = 100;
    /** The most days a royal village catches up at once (a long time unloaded). */
    static final int MOST_DAYS = 30;
    /** A king governs a village from anywhere on its land, as far as the land reaches. */
    static final int REACH = Land.MAX_REACH;
    /** Lines of the reign the panel shows. */
    static final int LATELY = 6;
    /** The garrison panel opened from the governance stays open this far from where the king stood. */
    static final double GARRISON_REACH = 16;
    private static final long SALT = 0x47_4F_56_45_52_4EL;

    private final Supplier<Optional<ServerRuntime>> runtime;
    private final Supplier<WorldContent> content;
    private volatile Predicate<ServerLevel> enabled = level -> true;
    private volatile Supplier<GovernanceSettings> settings = () -> GovernanceSettings.DEFAULT;
    private volatile MinecraftServer server;
    private long ticks;

    public Governance(Supplier<Optional<ServerRuntime>> runtime, Supplier<WorldContent> content) {
        this.runtime = runtime;
        this.content = content;
        LevelDefense.keptBy(village -> Optional.ofNullable(server)
                .flatMap(running -> data(running.overworld()).reign(village.id()))
                .map(Reign::garrison).orElse(Reign.FREE));
    }

    /** Set once by the composition root: whether governance runs in a level (the switch), and its numbers. */
    public void configuredBy(Predicate<ServerLevel> switchedOn, Supplier<GovernanceSettings> numbers) {
        enabled = switchedOn;
        settings = numbers;
    }

    public GovernanceSettings settings() {
        return settings.get();
    }

    /** Whether governance runs in {@code level} now. */
    public boolean on(ServerLevel level) {
        return enabled.test(level) && settings.get().enabled();
    }

    /** The realms of the world, kept with the overworld. */
    public static RealmsSavedData data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(RealmsSavedData.TYPE);
    }

    /**
     * The governance port of the world {@code level} is in: who governs a village. The one door for
     * any feature that asks whether a player governs a village (the Cartographer's Hand among them).
     */
    public static Governors governors(ServerLevel level) {
        return data(level).realms();
    }

    // --- The charter ---

    /** {@code player} uses the Right to Rule: whether a realm was founded (they are told either way). */
    public boolean found(ServerPlayer player) {
        var level = player.level();
        var dimension = dimensionOf(level);
        var outcome = !on(level) ? new RoyalFounding.Result(RoyalFounding.Outcome.DISABLED, Optional.empty())
                : dimension.map(found -> RoyalFounding.found(player, found, data(level), settings.get(), content.get()))
                .orElse(new RoyalFounding.Result(RoyalFounding.Outcome.NOT_HERE, Optional.empty()));
        var key = "citymustgrow.governance.charter." + outcome.outcome().name().toLowerCase(Locale.ROOT);
        player.displayClientMessage(outcome.village().map(village -> Component.translatable(key, village.name()))
                .orElseGet(() -> Component.translatable(key, settings.get().foundingDistance())), false);
        outcome.village().ifPresent(village -> CityMustGrow.LOG.info("{} founds the realm of {} at {}", player.getName().getString(),
                village.name(), village.site().center()));
        return outcome.outcome() == RoyalFounding.Outcome.FOUNDED;
    }

    // --- The days ---

    /** Loader hook, every server tick: now and then, each royal village takes the days it lived. */
    public void tick(MinecraftServer running) {
        server = running;
        if (++ticks % EVERY != 0) {
            return;
        }
        var data = data(running.overworld());
        for (var reign : data.realms().all()) {
            var found = find(reign.village().value());
            if (found.isEmpty()) {
                data.end(reign.village());
                continue;
            }
            if (on(found.get().dimension().level())) {
                live(found.get().dimension(), found.get().village(), reign, data);
            }
        }
    }

    /** The village of a reign, and the dimension it is in. */
    public record Seat(DimensionRuntime dimension, Village village) {
    }

    private Optional<Seat> find(UUID village) {
        return runtime.get().stream().flatMap(server -> server.dimensions().stream())
                .flatMap(dimension -> dimension.villages().find(new com.devscafe.citymustgrow.core.village.VillageId(village))
                        .map(found -> new Seat(dimension, found)).stream())
                .findFirst();
    }

    /** {@code village} takes the days it lived since its reign last looked, at most {@link #MOST_DAYS}. */
    public void live(DimensionRuntime dimension, Village village, Reign start, RealmsSavedData data) {
        long today = village.day();
        var reign = Optional.of(start);
        for (long day = Math.max(start.lastDay() + 1, today - MOST_DAYS + 1); day <= today && reign.isPresent(); day++) {
            reign = take(dimension, village, reign.get(), day);
        }
        reign.ifPresentOrElse(data::put, () -> data.end(village.id()));
        dimension.villages().save(village);
    }

    /** One day of {@code reign}, and what its ills do in the world. The reign after it, empty if the king was thrown out. */
    public Optional<Reign> take(DimensionRuntime dimension, Village village, Reign reign, long day) {
        var level = dimension.level();
        var random = SimRandom.seeded(level.getSeed()).fork(SALT).fork(village.id().value().getMostSignificantBits())
                .fork(village.id().value().getLeastSignificantBits()).fork(day);
        var taken = Reigning.day(reign, village, content.get().economy().diet(), day, settings.get(), random);
        taken.events().forEach(event -> {
            IN_THE_WORLD.getOrDefault(event.kind(), (d, v, e) -> { }).happen(dimension, village, event);
            tellKing(level, reign.king(), Component.translatable("citymustgrow.governance.event." + event.key(), village.name(),
                    event.amount()));
        });
        return taken.reign();
    }

    /** What an ill does in the world. */
    @FunctionalInterface
    private interface InTheWorld {
        void happen(DimensionRuntime dimension, Village village, Reigning.Event event);
    }

    private static final Map<Reigning.Kind, InTheWorld> IN_THE_WORLD = new EnumMap<>(Map.of(
            Reigning.Kind.FAMINE, (dimension, village, event) -> layDown(dimension.level(), event, true),
            Reigning.Kind.REVOLT_CRUSHED, (dimension, village, event) -> layDown(dimension.level(), event, false),
            Reigning.Kind.DESERTION, (dimension, village, event) -> dimension.defense().dismissNow(village)));

    /** The bodies of those who died lie down: starved, or fallen to the guards. */
    private static void layDown(ServerLevel level, Reigning.Event event, boolean starved) {
        event.bodies().forEach(body -> {
            if (level.getEntity(body) instanceof LivingEntity living && living.isAlive()) {
                living.hurtServer(level, starved ? level.damageSources().starve() : level.damageSources().generic(), Float.MAX_VALUE);
            }
        });
    }

    private static void tellKing(ServerLevel level, UUID king, Component message) {
        var player = level.getServer().getPlayerList().getPlayer(king);
        if (player != null) {
            player.displayClientMessage(message, false);
        }
    }

    // --- The king's governance ---

    /** The royal village {@code player} governs where they stand: the nearest of theirs whose land reaches them. */
    public Optional<Seat> governed(ServerPlayer player) {
        var level = player.level();
        var here = com.devscafe.citymustgrow.common.world.SettlementScanner.position(player.blockPosition());
        var governors = governors(level);
        return dimensionOf(level).flatMap(dimension -> dimension.villages().all().stream()
                .filter(village -> governors.governs(player.getUUID(), village.id()))
                .filter(village -> village.site().center().horizontalDistanceSquared(here) <= (long) REACH * REACH)
                .min(Comparator.comparingLong(village -> village.site().center().horizontalDistanceSquared(here)))
                .map(village -> new Seat(dimension, village)));
    }

    /**
     * Loader hook: what a king does with his village ({@link GovernAct}). Done or refused (he is
     * told why), the panel is sent again as it now is; empty if he governs no village where he stands.
     */
    public Optional<GovernPanel> onAct(ServerPlayer player, GovernAct act) {
        var seat = governed(player);
        var reign = seat.flatMap(found -> data(player.level()).reign(found.village().id()));
        if (seat.isEmpty() || reign.isEmpty() || !on(player.level())) {
            player.displayClientMessage(Component.translatable("citymustgrow.governance.not_king"), true);
            return Optional.empty();
        }
        var outcome = ACTS.get(act.action()).act(this, player, seat.get(), reign.get(), act.arg());
        if (outcome.isPresent()) {
            ClientPayloads.send(player, outcome.get());
            return Optional.empty();
        }
        var panel = panel(seat.get(), data(player.level()).reign(seat.get().village().id()).orElse(reign.get()));
        ClientPayloads.send(player, panel);
        return Optional.of(panel);
    }

    /** What an act does; a payload to send instead of the panel (the garrison), or empty. */
    @FunctionalInterface
    private interface Act {
        Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> act(Governance governance, ServerPlayer king, Seat seat, Reign reign,
                                                                       String arg);
    }

    private static final Map<GovernAct.Action, Act> ACTS = new EnumMap<>(Map.of(
            GovernAct.Action.OPEN, (governance, king, seat, reign, arg) -> Optional.empty(),
            GovernAct.Action.TAX, Governance::tax,
            GovernAct.Action.DECREE, Governance::decree,
            GovernAct.Action.COLLECT, Governance::collect,
            GovernAct.Action.RECRUIT, Governance::recruit,
            GovernAct.Action.DISMISS, Governance::dismiss,
            GovernAct.Action.GARRISON, (governance, king, seat, reign, arg) -> Optional.of(seat.dimension().defense().garrisonOf(
                    seat.village(), new MarketOffer.Anchor(king.getX(), king.getY(), king.getZ(), GARRISON_REACH)))));

    private Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> tax(ServerPlayer king, Seat seat, Reign reign, String arg) {
        named(Tax.values(), arg).ifPresent(tax -> data(king.level()).put(reign.withTax(tax)));
        return Optional.empty();
    }

    private Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> decree(ServerPlayer king, Seat seat, Reign reign, String arg) {
        named(Decree.values(), arg).ifPresent(decree -> {
            var village = seat.village();
            long day = village.day();
            var verdict = Reigning.decree(reign, village, content.get().economy().diet(), decree, day);
            if (verdict == Reigning.Verdict.GO) {
                data(king.level()).put(reign.withDecree(decree, day));
                seat.dimension().villages().save(village);
            }
            king.displayClientMessage(Component.translatable("citymustgrow.governance.decree." + verdict.name().toLowerCase(Locale.ROOT),
                    Component.translatable("citymustgrow.governance.decree.name." + arg)), true);
        });
        return Optional.empty();
    }

    private Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> collect(ServerPlayer king, Seat seat, Reign reign, String arg) {
        long owed = reign.purse();
        int stack = Items.EMERALD.getDefaultMaxStackSize();
        for (long left = owed; left > 0; left -= stack) {
            var emeralds = new ItemStack(Items.EMERALD, (int) Math.min(stack, left));
            if (!king.getInventory().add(emeralds)) {
                king.drop(emeralds, false);
            }
        }
        data(king.level()).put(reign.collected());
        king.displayClientMessage(Component.translatable("citymustgrow.governance.collected", owed), true);
        return Optional.empty();
    }

    private Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> recruit(ServerPlayer king, Seat seat, Reign reign, String arg) {
        var defense = seat.dimension().defense();
        boolean raised = defense.raiseNow(seat.village());
        data(king.level()).put(reign.withGarrison(defense.guards(seat.village())));
        king.displayClientMessage(Component.translatable(raised ? "citymustgrow.governance.recruited" : "citymustgrow.governance.not_recruited"),
                true);
        return Optional.empty();
    }

    private Optional<com.devscafe.citymustgrow.protocol.GarrisonPanel> dismiss(ServerPlayer king, Seat seat, Reign reign, String arg) {
        var defense = seat.dimension().defense();
        boolean dismissed = defense.dismissNow(seat.village());
        data(king.level()).put(reign.withGarrison(defense.guards(seat.village())));
        king.displayClientMessage(Component.translatable(dismissed ? "citymustgrow.governance.dismissed" : "citymustgrow.governance.not_dismissed"),
                true);
        return Optional.empty();
    }

    private static <E extends Enum<E>> Optional<E> named(E[] values, String name) {
        return java.util.Arrays.stream(values).filter(value -> value.name().equalsIgnoreCase(name)).findFirst();
    }

    /** The governance panel of the royal village of {@code seat} under {@code reign}. */
    public GovernPanel panel(Seat seat, Reign reign) {
        var village = seat.village();
        var diet = content.get().economy().diet();
        long day = village.day();
        var facts = Facts.of(village, diet);
        var factors = Reigning.outlook(reign, village, diet, day, settings.get()).entrySet().stream()
                .map(entry -> new GovernPanel.Mood(entry.getKey().name().toLowerCase(Locale.ROOT), entry.getValue()))
                .toList();
        var entries = village.life().chronicle().entries();
        var lately = entries.reversed().stream()
                .filter(entry -> entry.key().startsWith("realm_"))
                .limit(LATELY)
                .map(entry -> new GovernPanel.Line(entry.day(), entry.key(), entry.amount()))
                .toList();
        var decree = reign.decreeOn(day + 1);
        return new GovernPanel(village.name(), reign.kingName(), Math.max(0, day - reign.crownedDay()), reign.young(day, settings.get()),
                reign.contentment(), reign.stage().name().toLowerCase(Locale.ROOT), factors, reign.tax().name().toLowerCase(Locale.ROOT),
                decree.map(made -> made.name().toLowerCase(Locale.ROOT)).orElse(""),
                decree.map(made -> (int) Math.max(0, reign.decreeUntil() - day)).orElse(0), reign.purse(), village.census().inDefense(),
                seat.dimension().defense().guardCap(village), village.population(),
                Math.min(Integer.MAX_VALUE, facts.foodDays()), village.stockpile().amount(Reigning.EMERALD), lately);
    }

    private Optional<DimensionRuntime> dimensionOf(ServerLevel level) {
        return runtime.get().flatMap(server -> server.dimension(level.dimension()));
    }

    /** The reigns of every royal village (debug, GameTests). */
    public static List<Reign> reigns(ServerLevel level) {
        return data(level).realms().all();
    }
}
