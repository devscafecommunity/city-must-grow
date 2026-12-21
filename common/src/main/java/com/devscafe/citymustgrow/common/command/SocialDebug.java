package com.devscafe.citymustgrow.common.command;

import static com.mojang.brigadier.arguments.IntegerArgumentType.getInteger;
import static com.mojang.brigadier.arguments.IntegerArgumentType.integer;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.server.ServerRuntime;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Courtship;
import com.devscafe.citymustgrow.core.social.Relation;
import com.devscafe.citymustgrow.core.social.SocialReport;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Village;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /citymustgrow debug social ...}: the social life of the villages laid bare for an operator
 * (decisions conversas-e-relacoes and vida-social-e-gente-propria), and set by hand to try what a
 * relation, a conduct or a courtship leads to.
 *
 * <ul>
 *   <li>{@code social} (or {@code social person}): the person looked at, or the nearest within
 *       {@link #REACH} blocks: temper, tastes, friends and rivals, and how they stand with you.</li>
 *   <li>{@code social player [player]}: a player's conduct, traits, fame and heart.</li>
 *   <li>{@code social village}: the nearest village's mood, weddings, the word going round and its
 *       warmest and coldest relations.</li>
 *   <li>{@code social set relation <value>}, {@code social set conduct <axis> <value>},
 *       {@code social set courtship <progress>}: set by hand, for you and the person looked at.</li>
 * </ul>
 */
public final class SocialDebug {

    private static final String PREFIX = "[City Must Grow] ";
    /** How far the person asked about may stand. */
    static final double REACH = 8;
    private static final int VILLAGE_RANGE = 128;

    /** The axes of a conduct, by the name a command gives them, and how each is set. */
    private record Axis(String name, AxisSetter set) {
    }

    @FunctionalInterface
    private interface AxisSetter {
        Conduct with(Conduct conduct, int value);
    }

    private static final List<Axis> AXES = List.of(
            new Axis("generosity", (shown, value) -> new Conduct(value, shown.honesty(), shown.mercy(), shown.valor())),
            new Axis("honesty", (shown, value) -> new Conduct(shown.generosity(), value, shown.mercy(), shown.valor())),
            new Axis("mercy", (shown, value) -> new Conduct(shown.generosity(), shown.honesty(), value, shown.valor())),
            new Axis("valor", (shown, value) -> new Conduct(shown.generosity(), shown.honesty(), shown.mercy(), value)));

    private final VillagerSocial social;
    private final Supplier<Optional<ServerRuntime>> runtime;

    private SocialDebug(VillagerSocial social, Supplier<Optional<ServerRuntime>> runtime) {
        this.social = social;
        this.runtime = runtime;
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, VillagerSocial social,
                                Supplier<Optional<ServerRuntime>> runtime) {
        var command = new SocialDebug(social, runtime);
        LiteralArgumentBuilder<CommandSourceStack> conduct = literal("conduct");
        for (var axis : AXES) {
            conduct.then(literal(axis.name()).then(argument("value", integer(-Conduct.MOST, Conduct.MOST))
                    .executes(ctx -> command.setConduct(ctx, axis, getInteger(ctx, "value")))));
        }
        dispatcher.register(literal(CityMustGrowApi.MOD_ID)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(literal("debug")
                        .then(literal("social")
                                .executes(command::person)
                                .then(literal("person").executes(command::person))
                                .then(literal("player")
                                        .executes(ctx -> command.player(ctx, ctx.getSource().getPlayerOrException()))
                                        .then(argument("player", EntityArgument.player())
                                                .executes(ctx -> command.player(ctx, EntityArgument.getPlayer(ctx, "player")))))
                                .then(literal("village").executes(command::village))
                                .then(literal("set")
                                        .then(literal("relation").then(argument("value", integer(Relation.MIN, Relation.MAX))
                                                .executes(ctx -> command.setRelation(ctx, getInteger(ctx, "value")))))
                                        .then(conduct)
                                        .then(literal("courtship").then(argument("progress", integer(0, Courtship.RIPE))
                                                .executes(ctx -> command.setCourtship(ctx, getInteger(ctx, "progress")))))))));
    }

    /** The person asked about and, for a player asking, how they stand with them. */
    private int person(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        var found = personNear(source);
        if (found.isEmpty()) {
            return fail(context, "no one of a village within " + (int) REACH + " blocks");
        }
        var person = found.get();
        var village = person.village();
        var profession = bodyOf(source, person).map(body -> VillagerSocial.profession(body, person.inhabitant()))
                .orElse(person.inhabitant().trade());
        var lines = new ArrayList<>(SocialReport.person(new SocialReport.Person(person.inhabitant(), profession),
                village.census().livingPeople()));
        lines.add("of " + village.name() + ", whose mood is " + social.mood(source.getLevel(), village).key());
        if (source.getEntity() instanceof ServerPlayer player) {
            var data = VillagerSocial.social(source.getLevel());
            var acquaintances = data.of(village.id());
            var id = person.inhabitant().id();
            lines.addAll(SocialReport.with(id, acquaintances.of(id, player.getUUID()), acquaintances.favour(id, player.getUUID()),
                    acquaintances.ties(id, player.getUUID()), data.conduct(player.getUUID()), village.day()));
        }
        lines.forEach(line -> reply(context, line));
        return lines.size();
    }

    /** A player's conduct and heart. */
    private int player(CommandContext<CommandSourceStack> context, ServerPlayer player) {
        var level = context.getSource().getLevel();
        var data = VillagerSocial.social(level);
        var lines = SocialReport.player(player.getGameProfile().name(), data.conduct(player.getUUID()), data.heart(player.getUUID()),
                person -> nameOf(level, person));
        lines.forEach(line -> reply(context, line));
        return lines.size();
    }

    /** The nearest village's social state. */
    private int village(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        var level = source.getLevel();
        var village = nearestVillage(source);
        if (village.isEmpty()) {
            return fail(context, "no village within " + VILLAGE_RANGE + " blocks");
        }
        var acquaintances = VillagerSocial.social(level).of(village.get().id());
        var lines = SocialReport.village(village.get().name(), social.mood(level, village.get()), village.get().census().weddings(),
                acquaintances.words(), acquaintances.entries(), village.get().day(), person -> nameOf(level, person),
                player -> playerName(level, player));
        lines.forEach(line -> reply(context, line));
        return lines.size();
    }

    private int setRelation(CommandContext<CommandSourceStack> context, int value) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var found = personNear(context.getSource());
        if (found.isEmpty()) {
            return fail(context, "no one of a village within " + (int) REACH + " blocks");
        }
        var person = found.get();
        var data = VillagerSocial.social(context.getSource().getLevel());
        var acquaintances = data.of(person.village().id());
        var id = person.inhabitant().id();
        var after = acquaintances.moved(id, player.getUUID(), value - acquaintances.of(id, player.getUUID()).value());
        data.setDirty();
        reply(context, person.inhabitant().fullName() + " now stands at " + after.value() + " (" + after.band().key() + ") with you");
        return 1;
    }

    private int setConduct(CommandContext<CommandSourceStack> context, Axis axis, int value) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var data = VillagerSocial.social(context.getSource().getLevel());
        var after = axis.set().with(data.conduct(player.getUUID()), value);
        data.setConduct(player.getUUID(), after);
        reply(context, "your " + axis.name() + " is now " + value + "; fame " + after.fame());
        return 1;
    }

    private int setCourtship(CommandContext<CommandSourceStack> context, int progress) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var data = VillagerSocial.social(context.getSource().getLevel());
        var heart = data.heart(player.getUUID());
        if (heart.courting().isEmpty()) {
            return fail(context, "you court no one: begin a courtship at a person's card first");
        }
        UnaryOperator<Courtship> to = courtship -> courtship.moved(progress - courtship.progress());
        data.setHeart(player.getUUID(), new Courtship.Heart(heart.courting().map(to), heart.married()));
        reply(context, "your courtship stands at " + progress + "/" + Courtship.RIPE);
        return 1;
    }

    /**
     * The person of a village the source looks at within {@link #REACH} blocks; else the one nearest
     * to it.
     */
    private Optional<VillagerSocial.Person> personNear(CommandSourceStack source) {
        var level = source.getLevel();
        var at = source.getPosition();
        var box = new net.minecraft.world.phys.AABB(at, at).inflate(REACH);
        var near = level.getEntitiesOfClass(Actor.class, box, actor -> actor.distanceToSqr(at) <= REACH * REACH);
        var looked = source.getEntity() == null ? Optional.<Actor>empty() : near.stream()
                .filter(actor -> actor.getBoundingBox().inflate(0.3).clip(source.getEntity().getEyePosition(),
                        source.getEntity().getEyePosition().add(source.getEntity().getLookAngle().scale(REACH))).isPresent())
                .min(Comparator.comparingDouble(actor -> actor.distanceToSqr(at)));
        var asked = looked.or(() -> near.stream().filter(actor -> social.who(actor).isPresent())
                .min(Comparator.comparingDouble(actor -> actor.distanceToSqr(at))));
        return asked.flatMap(social::who);
    }

    private static Optional<Actor> bodyOf(CommandSourceStack source, VillagerSocial.Person person) {
        return person.inhabitant().body().map(source.getLevel()::getEntity).filter(Actor.class::isInstance).map(Actor.class::cast);
    }

    private Optional<Village> nearestVillage(CommandSourceStack source) {
        return runtime.get().flatMap(server -> server.dimension(source.getLevel().dimension()))
                .flatMap(dimension -> dimension.nearestVillage(BlockPos.containing(source.getPosition()), VILLAGE_RANGE));
    }

    /** A person's name, whichever village of the level they are of; their id if none knows them. */
    private String nameOf(ServerLevel level, InhabitantId person) {
        return runtime.get().flatMap(server -> server.dimension(level.dimension()))
                .flatMap(dimension -> dimension.villages().all().stream()
                        .flatMap(village -> village.census().find(person).stream()).findFirst())
                .map(com.devscafe.citymustgrow.core.village.Inhabitant::fullName)
                .orElse(person.value().toString());
    }

    private static String playerName(ServerLevel level, UUID player) {
        var online = level.getServer().getPlayerList().getPlayer(player);
        return online == null ? player.toString() : online.getGameProfile().name();
    }

    private static void reply(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + message), false);
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(PREFIX + message));
        return 0;
    }
}
