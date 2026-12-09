package com.devscafe.citymustgrow.common.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.devscafe.citymustgrow.common.edit.Change;
import com.devscafe.citymustgrow.common.edit.Clipboard;
import com.devscafe.citymustgrow.common.edit.EditSession;
import com.devscafe.citymustgrow.common.edit.EditSessions;
import com.devscafe.citymustgrow.common.edit.EditWand;
import com.devscafe.citymustgrow.common.edit.Edits;
import com.devscafe.citymustgrow.core.edit.Box;
import com.devscafe.citymustgrow.core.village.Position;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.blocks.BlockPredicateArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

/**
 * {@code /citymustgrow edit ...}: the mod's own world editor, for whoever builds and tests with it.
 *
 * <ul>
 * <li>selecting: {@code wand} (left click the first corner, right click the second), {@code pos1}
 * and {@code pos2} (here, or at a position), {@code expand}, {@code contract}, {@code shift}
 * (an amount and a direction: {@code up}, {@code down}, a compass point, or {@code me}, the way
 * the source looks, which is also the default), {@code expand vert}, {@code size}, {@code show},
 * {@code desel};
 * <li>writing: {@code set <block>}, {@code replace <which> <block>}, {@code walls <block>},
 * {@code faces <block>}, {@code move}, {@code stack}; {@code count <which>} writes nothing;
 * <li>the clipboard: {@code copy}, {@code cut}, {@code paste} (or {@code paste noair}),
 * {@code rotate <degrees>}, {@code flip};
 * <li>{@code undo} and {@code redo}, any number of times;
 * <li>{@code save <id>} writes the selection as a structure template, {@code load <id>} takes any
 * template (the game's too) into the clipboard.
 * </ul>
 *
 * Server-side only, like the debug commands: every message is a literal component.
 */
public final class EditCommands {

    private static final String PREFIX = "[City Must Grow] ";
    private static final List<String> DIRECTIONS = List.of("me", "back", "up", "down", "north", "south", "east", "west");
    /** A selection's outline is drawn with no more sparks than this. */
    private static final int MAX_SPARKS = 480;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final EditSessions sessions;

    private EditCommands(EditSessions sessions) {
        this.sessions = sessions;
    }

    @FunctionalInterface
    private interface Directed {
        int run(CommandContext<CommandSourceStack> context, int amount, Direction direction);
    }

    @FunctionalInterface
    private interface OnSelection {
        int run(ServerLevel level, EditSession session, Box box) throws CommandSyntaxException;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(CommandBuildContext build, EditSessions sessions) {
        var edit = new EditCommands(sessions);
        return literal("edit")
                .executes(ctx -> reply(ctx, "wand, pos1, pos2, expand, contract, shift, size, show, desel | set, replace, walls, "
                        + "faces, move, stack, count | copy, cut, paste, rotate, flip | undo, redo | save, load"))
                .then(literal("wand").executes(edit::wand))
                .then(literal("pos1").executes(ctx -> edit.pick(ctx, true, here(ctx)))
                        .then(argument("pos", BlockPosArgument.blockPos())
                                .executes(ctx -> edit.pick(ctx, true, BlockPosArgument.getBlockPos(ctx, "pos")))))
                .then(literal("pos2").executes(ctx -> edit.pick(ctx, false, here(ctx)))
                        .then(argument("pos", BlockPosArgument.blockPos())
                                .executes(ctx -> edit.pick(ctx, false, BlockPosArgument.getBlockPos(ctx, "pos")))))
                .then(literal("desel").executes(edit::deselect))
                .then(literal("size").executes(ctx -> edit.onSelection(ctx, (level, session, box) -> reply(ctx, describe(box)))))
                .then(literal("show").executes(ctx -> edit.onSelection(ctx, (level, session, box) -> {
                    show(level, box);
                    return reply(ctx, describe(box));
                })))
                .then(edit.directed(literal("expand"), 1, 4096, edit::expand)
                        .then(literal("vert").executes(edit::expandVertically)))
                .then(edit.directed(literal("contract"), 1, 4096, edit::contract))
                .then(edit.directed(literal("shift"), 1, 4096, edit::shift))
                .then(literal("set").then(argument("block", BlockStateArgument.block(build))
                        .executes(ctx -> edit.write(ctx, Edits.Part.ALL, block(ctx), any -> true))))
                .then(literal("walls").then(argument("block", BlockStateArgument.block(build))
                        .executes(ctx -> edit.write(ctx, Edits.Part.WALLS, block(ctx), any -> true))))
                .then(literal("faces").then(argument("block", BlockStateArgument.block(build))
                        .executes(ctx -> edit.write(ctx, Edits.Part.FACES, block(ctx), any -> true))))
                .then(literal("replace").then(argument("which", BlockPredicateArgument.blockPredicate(build))
                        .then(argument("block", BlockStateArgument.block(build))
                                .executes(ctx -> edit.write(ctx, Edits.Part.ALL, block(ctx),
                                        BlockPredicateArgument.getBlockPredicate(ctx, "which"))))))
                .then(literal("count").then(argument("which", BlockPredicateArgument.blockPredicate(build))
                        .executes(edit::count)))
                .then(edit.directed(literal("move"), 1, 4096, edit::move))
                .then(edit.directed(literal("stack"), 1, 256, edit::stack))
                .then(literal("copy").executes(ctx -> edit.copy(ctx, false)))
                .then(literal("cut").executes(ctx -> edit.copy(ctx, true)))
                .then(literal("paste").executes(ctx -> edit.paste(ctx, true))
                        .then(literal("noair").executes(ctx -> edit.paste(ctx, false))))
                .then(literal("rotate").then(argument("degrees", IntegerArgumentType.integer(-270, 270))
                        .executes(edit::rotate)))
                .then(literal("flip").executes(ctx -> edit.flip(ctx, facing(ctx)))
                        .then(direction().executes(ctx -> edit.flip(ctx, direction(ctx)))))
                .then(literal("undo").executes(ctx -> edit.undo(ctx, 1, true))
                        .then(argument("times", IntegerArgumentType.integer(1, EditSession.HISTORY))
                                .executes(ctx -> edit.undo(ctx, IntegerArgumentType.getInteger(ctx, "times"), true))))
                .then(literal("redo").executes(ctx -> edit.undo(ctx, 1, false))
                        .then(argument("times", IntegerArgumentType.integer(1, EditSession.HISTORY))
                                .executes(ctx -> edit.undo(ctx, IntegerArgumentType.getInteger(ctx, "times"), false))))
                .then(literal("save").then(argument("id", IdentifierArgument.id()).executes(edit::save)))
                .then(literal("load").then(argument("id", IdentifierArgument.id()).executes(edit::load)));
    }

    /** {@code name <amount>} towards where the source looks, or {@code name <amount> <direction>}. */
    private LiteralArgumentBuilder<CommandSourceStack> directed(LiteralArgumentBuilder<CommandSourceStack> name, int min,
                                                                int max, Directed action) {
        return name.then(argument("amount", IntegerArgumentType.integer(min, max))
                .executes(ctx -> action.run(ctx, IntegerArgumentType.getInteger(ctx, "amount"), facing(ctx)))
                .then(direction().executes(ctx -> action.run(ctx, IntegerArgumentType.getInteger(ctx, "amount"),
                        direction(ctx)))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> direction() {
        return argument("direction", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(DIRECTIONS, builder));
    }

    private static Direction direction(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var word = StringArgumentType.getString(context, "direction").toLowerCase(Locale.ROOT);
        return switch (word) {
            case "me", "forward" -> facing(context);
            case "back" -> facing(context).getOpposite();
            case "up", "u" -> Direction.UP;
            case "down", "d" -> Direction.DOWN;
            case "north", "n" -> Direction.NORTH;
            case "south", "s" -> Direction.SOUTH;
            case "east", "e" -> Direction.EAST;
            case "west", "w" -> Direction.WEST;
            default -> throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(
                    Component.literal("no direction " + word + " (" + String.join(", ", DIRECTIONS) + ")")).create();
        };
    }

    /** The way the source looks: up or down when it looks steeply, else the compass point. */
    private static Direction facing(CommandContext<CommandSourceStack> context) {
        var rotation = context.getSource().getRotation();
        if (rotation.x <= -60) {
            return Direction.UP;
        }
        if (rotation.x >= 60) {
            return Direction.DOWN;
        }
        return Direction.fromYRot(rotation.y);
    }

    private static BlockPos here(CommandContext<CommandSourceStack> context) {
        return BlockPos.containing(context.getSource().getPosition());
    }

    private static BlockState block(CommandContext<CommandSourceStack> context) {
        return BlockStateArgument.getBlock(context, "block").getState();
    }

    private int wand(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var wand = EditWand.stack();
        if (!player.getInventory().add(wand)) {
            player.drop(wand, false);
        }
        return reply(context, "left click a block for the first corner, right click for the second");
    }

    private int pick(CommandContext<CommandSourceStack> context, boolean first, BlockPos pos) {
        var level = context.getSource().getLevel();
        var session = sessions.of(context.getSource());
        session.pick(first, level.dimension(), pos);
        var selected = session.selection(level.dimension());
        selected.ifPresent(box -> show(level, box));
        return reply(context, "%s corner: %d %d %d%s".formatted(first ? "first" : "second", pos.getX(), pos.getY(), pos.getZ(),
                selected.map(box -> ", " + describe(box)).orElse("")));
    }

    private int deselect(CommandContext<CommandSourceStack> context) {
        sessions.of(context.getSource()).deselect();
        return reply(context, "nothing selected");
    }

    private int onSelection(CommandContext<CommandSourceStack> context, OnSelection action) throws CommandSyntaxException {
        var level = context.getSource().getLevel();
        var session = sessions.of(context.getSource());
        var selected = session.selection(level.dimension());
        if (selected.isEmpty()) {
            return fail(context, "pick two corners first (edit wand, or edit pos1 and edit pos2)");
        }
        return action.run(level, session, selected.get());
    }

    /** As {@link #onSelection}, for an action that writes {@code target}: refused if that is too much or not loaded. */
    private int writing(CommandContext<CommandSourceStack> context, java.util.function.UnaryOperator<Box> target,
                        OnSelection action) throws CommandSyntaxException {
        return onSelection(context, (level, session, box) -> {
            var refusal = Edits.refusal(level, target.apply(box));
            return refusal.isPresent() ? fail(context, refusal.get()) : action.run(level, session, box);
        });
    }

    private int done(CommandContext<CommandSourceStack> context, EditSession session, Change change, String what) {
        session.remember(change);
        return reply(context, "%s: %d blocks changed".formatted(what, change.size()));
    }

    private int reselect(CommandContext<CommandSourceStack> context, ServerLevel level, EditSession session, Box box) {
        session.select(level.dimension(), box);
        show(level, box);
        return reply(context, describe(box));
    }

    private int expand(CommandContext<CommandSourceStack> context, int amount, Direction towards) {
        return quietly(context, (level, session, box) -> {
            var by = towards.getUnitVec3i().multiply(amount);
            return reselect(context, level, session, box.grown(by.getX(), by.getY(), by.getZ()));
        });
    }

    private int expandVertically(CommandContext<CommandSourceStack> context) {
        return quietly(context, (level, session, box) -> reselect(context, level, session,
                new Box(new Position(box.min().x(), level.getMinY(), box.min().z()),
                        new Position(box.max().x(), level.getMaxY(), box.max().z()))));
    }

    private int contract(CommandContext<CommandSourceStack> context, int amount, Direction from) {
        return quietly(context, (level, session, box) -> {
            // "contract 2 up" takes two off the bottom: the selection shrinks towards where it is told.
            var by = from.getOpposite().getUnitVec3i().multiply(amount);
            return reselect(context, level, session, box.shrunk(by.getX(), by.getY(), by.getZ()));
        });
    }

    private int shift(CommandContext<CommandSourceStack> context, int amount, Direction towards) {
        return quietly(context, (level, session, box) -> {
            var by = towards.getUnitVec3i().multiply(amount);
            return reselect(context, level, session, box.moved(by.getX(), by.getY(), by.getZ()));
        });
    }

    /** {@link #onSelection} for the actions that cannot fail to parse. */
    private int quietly(CommandContext<CommandSourceStack> context, OnSelection action) {
        try {
            return onSelection(context, action);
        } catch (CommandSyntaxException e) {
            return fail(context, e.getMessage());
        }
    }

    private int write(CommandContext<CommandSourceStack> context, Edits.Part part, BlockState state,
                      Predicate<BlockInWorld> over) throws CommandSyntaxException {
        return writing(context, box -> box, (level, session, box) ->
                done(context, session, Edits.set(level, box, part, state, over), "set"));
    }

    private int count(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var which = BlockPredicateArgument.getBlockPredicate(context, "which");
        return writing(context, box -> box, (level, session, box) -> {
            long found = Edits.count(level, box, which);
            reply(context, "%d of %d blocks".formatted(found, box.volume()));
            return (int) Math.min(found, Integer.MAX_VALUE);
        });
    }

    private int move(CommandContext<CommandSourceStack> context, int amount, Direction towards) {
        var by = towards.getUnitVec3i().multiply(amount);
        try {
            return writing(context, box -> box.grown(by.getX(), by.getY(), by.getZ()), (level, session, box) -> {
                var change = Edits.move(level, box, by);
                session.select(level.dimension(), box.moved(by.getX(), by.getY(), by.getZ()));
                return done(context, session, change, "moved");
            });
        } catch (CommandSyntaxException e) {
            return fail(context, e.getMessage());
        }
    }

    private int stack(CommandContext<CommandSourceStack> context, int times, Direction towards) {
        Vec3i unit = towards.getUnitVec3i();
        try {
            return writing(context, box -> Edits.stacked(box, times, unit), (level, session, box) ->
                    done(context, session, Edits.stack(level, box, times, unit), "stacked"));
        } catch (CommandSyntaxException e) {
            return fail(context, e.getMessage());
        }
    }

    private int copy(CommandContext<CommandSourceStack> context, boolean cut) throws CommandSyntaxException {
        return writing(context, box -> box, (level, session, box) -> {
            session.clipboard(Clipboard.copy(level, box, here(context)));
            if (!cut) {
                return reply(context, "copied " + describe(box));
            }
            return done(context, session, Edits.set(level, box, Edits.Part.ALL, AIR, any -> true), "cut");
        });
    }

    private int paste(CommandContext<CommandSourceStack> context, boolean air) {
        var level = context.getSource().getLevel();
        var session = sessions.of(context.getSource());
        var clipboard = session.clipboard();
        if (clipboard.isEmpty()) {
            return fail(context, "nothing copied (edit copy, edit cut or edit load)");
        }
        var origin = here(context);
        var refusal = Edits.refusal(level, clipboard.get().boxAt(origin));
        if (refusal.isPresent()) {
            return fail(context, refusal.get());
        }
        return done(context, session, Edits.paste(level, clipboard.get(), origin, air), "pasted");
    }

    private int rotate(CommandContext<CommandSourceStack> context) {
        int degrees = Math.floorMod(IntegerArgumentType.getInteger(context, "degrees"), 360);
        var rotation = switch (degrees) {
            case 0 -> Optional.of(Rotation.NONE);
            case 90 -> Optional.of(Rotation.CLOCKWISE_90);
            case 180 -> Optional.of(Rotation.CLOCKWISE_180);
            case 270 -> Optional.of(Rotation.COUNTERCLOCKWISE_90);
            default -> Optional.<Rotation>empty();
        };
        if (rotation.isEmpty()) {
            return fail(context, "a quarter turn at a time: 90, 180 or 270");
        }
        return transform(context, clipboard -> clipboard.turned(rotation.get()), "turned " + degrees + " degrees");
    }

    private int flip(CommandContext<CommandSourceStack> context, Direction across) {
        if (across.getAxis() == Direction.Axis.Y) {
            return fail(context, "the clipboard flips east to west or north to south, not upside down");
        }
        var mirror = across.getAxis() == Direction.Axis.X ? Mirror.FRONT_BACK : Mirror.LEFT_RIGHT;
        return transform(context, clipboard -> clipboard.flipped(mirror),
                "flipped " + (mirror == Mirror.FRONT_BACK ? "east to west" : "north to south"));
    }

    private int transform(CommandContext<CommandSourceStack> context, java.util.function.UnaryOperator<Clipboard> how,
                          String what) {
        var session = sessions.of(context.getSource());
        var clipboard = session.clipboard();
        if (clipboard.isEmpty()) {
            return fail(context, "nothing copied (edit copy, edit cut or edit load)");
        }
        var turned = how.apply(clipboard.get());
        session.clipboard(turned);
        return reply(context, "clipboard %s: %dx%dx%d".formatted(what, turned.size().getX(), turned.size().getY(),
                turned.size().getZ()));
    }

    private int undo(CommandContext<CommandSourceStack> context, int times, boolean undo) {
        var session = sessions.of(context.getSource());
        var server = context.getSource().getServer();
        int changes = 0;
        int blocks = 0;
        for (int time = 0; time < times; time++) {
            var change = undo ? session.undo() : session.redo();
            if (change.isEmpty()) {
                break;
            }
            var level = server.getLevel(change.get().dimension());
            if (level == null) {
                continue;
            }
            if (undo) {
                change.get().undo(level);
            } else {
                change.get().redo(level);
            }
            changes++;
            blocks += change.get().size();
        }
        if (changes == 0) {
            return fail(context, undo ? "nothing to undo" : "nothing to redo");
        }
        return reply(context, "%s %d change%s: %d blocks".formatted(undo ? "undid" : "redid", changes, changes == 1 ? "" : "s",
                blocks));
    }

    private int save(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var id = IdentifierArgument.getId(context, "id");
        return writing(context, box -> box, (level, session, box) -> {
            try {
                return Edits.save(level, box, id, context.getSource().getTextName())
                        .map(file -> reply(context, "saved %s as %s (%s); debug build %s builds it in a village".formatted(
                                describe(box), id, file, id)))
                        .orElseGet(() -> fail(context, "could not save " + id));
            } catch (RuntimeException e) {
                return fail(context, "could not save " + id + ": " + e.getMessage());
            }
        });
    }

    private int load(CommandContext<CommandSourceStack> context) {
        var id = IdentifierArgument.getId(context, "id");
        var loaded = Edits.load(context.getSource().getLevel(), id);
        if (loaded.isEmpty()) {
            return fail(context, "no structure template " + id);
        }
        sessions.of(context.getSource()).clipboard(loaded.get());
        var size = loaded.get().size();
        return reply(context, "loaded %s: %dx%dx%d; edit paste puts its lowest corner where you stand".formatted(id,
                size.getX(), size.getY(), size.getZ()));
    }

    private static String describe(Box box) {
        return "%dx%dx%d (%d blocks) from %d %d %d to %d %d %d".formatted(box.width(), box.height(), box.depth(), box.volume(),
                box.min().x(), box.min().y(), box.min().z(), box.max().x(), box.max().y(), box.max().z());
    }

    /** Draws the box's twelve edges with sparks, fewer of them the bigger it is. */
    private static void show(ServerLevel level, Box box) {
        long edges = 4L * (box.width() + box.height() + box.depth());
        int step = (int) Math.max(1, (edges + MAX_SPARKS - 1) / MAX_SPARKS);
        double x0 = box.min().x();
        double y0 = box.min().y();
        double z0 = box.min().z();
        double x1 = box.max().x() + 1;
        double y1 = box.max().y() + 1;
        double z1 = box.max().z() + 1;
        for (double x = x0; x <= x1; x += step) {
            spark(level, x, y0, z0);
            spark(level, x, y0, z1);
            spark(level, x, y1, z0);
            spark(level, x, y1, z1);
        }
        for (double y = y0; y <= y1; y += step) {
            spark(level, x0, y, z0);
            spark(level, x0, y, z1);
            spark(level, x1, y, z0);
            spark(level, x1, y, z1);
        }
        for (double z = z0; z <= z1; z += step) {
            spark(level, x0, y0, z);
            spark(level, x0, y1, z);
            spark(level, x1, y0, z);
            spark(level, x1, y1, z);
        }
    }

    private static void spark(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 1, 0.0, 0.0, 0.0, 0.0);
    }

    private static int reply(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendSuccess(() -> Component.literal(PREFIX + message), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(Component.literal(PREFIX + message));
        return 0;
    }
}
