package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.cavalry.Steeds;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Knights really riding in the world (decision arvores-de-tropas §11): a knight comes with his own
 * horse and rides it, to his post, at a zombie; he gets off at a door, walks in, comes out and gets
 * back on the same horse; no player takes it; and a reload leaves one horse, his.
 */
final class CavalryGameTests {

    private static final String KNIGHT = "citymustgrow:troop/plains/knight";
    private static final BlockPos START = new BlockPos(6, 1, 24);
    /** Orders are given again as often as the defense gives them (a little more: a short test). */
    private static final int ORDERS_EVERY = 10;
    private static final double ARRIVED = 2.5;
    private static final double RUN = 0.9;

    private CavalryGameTests() {
    }

    /**
     * A knight is spawned on his horse: tamed, saddled, in iron, his and tagged so. Killed under him,
     * the horse drops neither saddle nor armor, and he goes on on foot, his horse lost.
     */
    static void aKnightSpawnedRidesHisOwnHorse(GameTestHelper helper) {
        buildFloor(helper);
        var knight = spawnKnight(helper, START);
        var killed = new Mob[1];
        helper.startSequence().thenWaitUntil(() -> {
            var horse = mountOf(helper, knight);
            helper.assertTrue(horse instanceof AbstractHorse tamed && tamed.isTamed(), "his horse is tamed");
            helper.assertTrue(horse.getItemBySlot(EquipmentSlot.SADDLE).is(Items.SADDLE), "his horse is saddled");
            helper.assertTrue(horse.getItemBySlot(EquipmentSlot.BODY).is(Items.IRON_HORSE_ARMOR),
                    "his horse is in iron, as his troop rides it: " + horse.getItemBySlot(EquipmentSlot.BODY));
            helper.assertTrue(horse instanceof AbstractHorse owned && owned.getOwnerReference() != null
                    && owned.getOwnerReference().getUUID().equals(knight.getUUID()), "the horse's owner is the knight");
            helper.assertTrue(knight.cavalry().steed().filter(horse.getUUID()::equals).isPresent(),
                    "the knight keeps which horse is his");
            helper.assertTrue(horse.isPersistenceRequired(), "his horse never despawns");
            helper.assertTrue(steeds(helper).size() == 1, "one horse, his: " + steeds(helper).size());
        }).thenExecute(() -> {
            killed[0] = mountOf(helper, knight);
            killed[0].kill(helper.getLevel());
        }).thenWaitUntil(() -> {
            helper.assertTrue(!knight.isPassenger() && knight.isAlive(), "his horse killed, the knight is on foot");
            helper.assertTrue(knight.cavalry().steed().isEmpty() && knight.cavalry().link().lostAt().isPresent(),
                    "and knows his horse is lost: " + knight.cavalry().link());
            var dropped = helper.getEntities(EntityType.ITEM).stream().map(item -> item.getItem().getItem()).toList();
            helper.assertTrue(!dropped.contains(Items.SADDLE) && !dropped.contains(Items.IRON_HORSE_ARMOR),
                    "a troop horse drops neither saddle nor armor: " + dropped);
        }).thenExecute(() -> {
            helper.getEntities(EntityType.ITEM).forEach(Entity::discard);
            cleanUp(helper, List.of(knight));
        }).thenSucceed();
    }

    /** Sent to a post across the field, he rides there, never off his horse on the way. */
    static void aMountedKnightRidesToHisPost(GameTestHelper helper) {
        buildFloor(helper);
        var knight = spawnKnight(helper, START);
        var post = new BlockPos(40, 1, 24);
        var walked = new AtomicBoolean();
        var mounted = new AtomicBoolean();
        var from = new double[1];
        helper.onEachTick(() -> {
            if (knight.isPassenger() && !mounted.getAndSet(true)) {
                from[0] = knight.getX();
            }
            walked.compareAndSet(false, mounted.get() && !knight.isPassenger());
            if (mounted.get() && helper.getTick() % ORDERS_EVERY == 0) {
                order(helper, knight, post);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(distance(helper, knight, post) <= ARRIVED, "the knight reaches his post: "
                    + distance(helper, knight, post) + " away");
            helper.assertTrue(knight.isPassenger() && !walked.get(), "he rode all the way, never on foot");
            helper.assertTrue(Math.abs(knight.getX() - from[0]) > 25, "and he crossed the field to get there");
            cleanUp(helper, List.of(knight));
        });
    }

    /**
     * Sent into a hut, he gets off at its door (no horse goes through one), walks in, the horse left
     * outside; sent out again, he walks out and gets back on the same horse.
     */
    static void aKnightGetsOffAtADoorAndBackOn(GameTestHelper helper) {
        buildFloor(helper);
        buildHut(helper);
        var knight = spawnKnight(helper, new BlockPos(14, 1, 24));
        var inside = new BlockPos(33, 1, 24);
        var outside = new BlockPos(16, 1, 24);
        var stage = new AtomicInteger();
        var horse = new UUID[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % ORDERS_EVERY != 0) {
                return;
            }
            switch (stage.get()) {
                case 0 -> {
                    if (knight.isPassenger()) {
                        horse[0] = knight.getVehicle().getUUID();
                        stage.set(1);
                    }
                }
                case 1 -> {
                    order(helper, knight, inside);
                    if (distance(helper, knight, inside) <= 1.5) {
                        helper.assertTrue(!knight.isPassenger(), "inside the hut he is on foot");
                        var steed = helper.getLevel().getEntity(horse[0]);
                        helper.assertTrue(steed != null && steed.isAlive()
                                && helper.relativePos(steed.blockPosition()).getX() < 30,
                                "his horse was left outside the door: " + steed);
                        stage.set(2);
                    }
                }
                default -> order(helper, knight, outside);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(stage.get() == 2, "the knight should have got into the hut on foot first");
            helper.assertTrue(knight.isPassenger() && knight.getVehicle().getUUID().equals(horse[0]),
                    "out of the hut he got back on the same horse: " + knight.getVehicle());
            helper.assertTrue(steeds(helper).size() == 1, "still one horse: " + steeds(helper).size());
            cleanUp(helper, List.of(knight));
        });
    }

    /**
     * A zombie comes within sight: he rides at it and kills it from the saddle; a baby one, the
     * smallest, so the saddle's reach (vanilla's: the horse's width, down to the rider's feet) is
     * shown to get down to it.
     */
    static void aMountedKnightKillsAZombieFromTheSaddle(GameTestHelper helper) {
        buildFloor(helper);
        var knight = spawnKnight(helper, START);
        var zombie = new Zombie[1];
        var struckOnFoot = new AtomicBoolean();
        var blows = new AtomicInteger();
        var health = new float[1];
        helper.onEachTick(() -> {
            if (zombie[0] == null && knight.isPassenger()) {
                // A helmet: the noon sun must not be what kills it.
                zombie[0] = helper.spawn(EntityType.ZOMBIE, START.offset(10, 0, 0));
                zombie[0].setBaby(true);
                zombie[0].setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                zombie[0].setNoAi(true);
                health[0] = zombie[0].getHealth();
            }
            if (zombie[0] != null && zombie[0].getHealth() < health[0]) {
                health[0] = zombie[0].getHealth();
                blows.incrementAndGet();
                struckOnFoot.compareAndSet(false, !knight.isPassenger());
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(zombie[0] != null && !zombie[0].isAlive(), "the knight should have killed the zombie");
            helper.assertTrue(zombie[0].getLastHurtByMob() == knight, "the knight killed it: " + zombie[0].getLastHurtByMob());
            helper.assertTrue(blows.get() > 0 && !struckOnFoot.get(), "every blow struck from the saddle (" + blows + ")");
            helper.assertTrue(knight.isPassenger(), "and he is still on his horse");
            cleanUp(helper, List.of(knight));
        });
    }

    /**
     * Nobody else rides a soldier's horse: a player using it, by hand, sneaking (its inventory) or
     * with a lead, gets nothing; neither while the knight rides it, nor left tied by the knight.
     */
    static void aPlayerCannotTakeAKnightsHorse(GameTestHelper helper) {
        buildFloor(helper);
        var knight = spawnKnight(helper, START);
        helper.startSequence().thenWaitUntil(() -> mountOf(helper, knight)).thenExecute(() -> {
            var horse = mountOf(helper, knight);
            var player = GameTestSupport.connectPlayer(helper, "ladrao");
            try {
                var at = horse.position();
                player.snapTo(at.x + 1.5, at.y, at.z, 90, 0);
                use(player, horse, false);
                helper.assertTrue(!player.isPassenger() && horse.getPassengers().equals(List.of(knight)),
                        "with the knight on, the player gets nothing");
                // The knight off his horse, left tied: he stands still from here on (no mind, no remount).
                knight.setNoAi(true);
                knight.stopRiding();
                knight.snapTo(at.x - 4, at.y, at.z, 0, 0);
                use(player, horse, false);
                helper.assertTrue(!player.isPassenger() && !horse.isVehicle(), "the player cannot ride the knight's horse");
                use(player, horse, true);
                helper.assertTrue(player.containerMenu == player.inventoryMenu, "nor open its saddle bags: " + player.containerMenu);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
                use(player, horse, false);
                helper.assertTrue(!horse.isLeashed(), "nor lead it away");
                helper.assertTrue(horse.getItemBySlot(EquipmentSlot.BODY).is(Items.IRON_HORSE_ARMOR)
                        && horse.getItemBySlot(EquipmentSlot.SADDLE).is(Items.SADDLE), "its saddle and armor stay on");
            } finally {
                helper.getLevel().getServer().getPlayerList().remove(player);
                cleanUp(helper, List.of(knight));
            }
        }).thenSucceed();
    }

    /**
     * Saved and loaded back, riding (he is saved inside his horse) and on foot beside it (each on its
     * own): one horse, the same, and he rides it.
     */
    static void aReloadedKnightKeepsOneHorse(GameTestHelper helper) {
        buildFloor(helper);
        var first = spawnKnight(helper, START);
        var stage = new AtomicInteger();
        var horse = new UUID[1];
        var knight = new Actor[] {first};
        helper.onEachTick(() -> {
            switch (stage.get()) {
                case 0 -> {
                    if (knight[0].isPassenger()) {
                        horse[0] = knight[0].getVehicle().getUUID();
                        // Riding: the horse is the root, the knight is saved inside it.
                        var reloaded = reload(helper, knight[0].getVehicle());
                        knight[0] = (Actor) reloaded.getFirstPassenger();
                        stage.set(1);
                    }
                }
                case 1 -> {
                    if (helper.getTick() > 60 && knight[0].isPassenger()) {
                        helper.assertTrue(knight[0].getVehicle().getUUID().equals(horse[0]), "reloaded riding, the same horse");
                        helper.assertTrue(steeds(helper).size() == 1, "one horse after a reload: " + steeds(helper).size());
                        knight[0].stopRiding();
                        // On foot: he is saved alone, his horse stays where it is.
                        knight[0] = (Actor) reload(helper, knight[0]);
                        stage.set(2);
                    }
                }
                default -> {
                }
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(stage.get() == 2 && helper.getTick() > 160, "reloaded twice, and given time");
            helper.assertTrue(knight[0].isPassenger() && knight[0].getVehicle().getUUID().equals(horse[0]),
                    "reloaded on foot, he gets back on his own horse: " + knight[0].getVehicle());
            helper.assertTrue(steeds(helper).size() == 1, "and there is still one horse: " + steeds(helper).size());
            cleanUp(helper, List.of(knight[0]));
        });
    }

    /** As a chunk unloading and loading again: saved with its passengers, taken out, put back. */
    private static Entity reload(GameTestHelper helper, Entity root) {
        var level = helper.getLevel();
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        helper.assertTrue(root.saveAsPassenger(output), "saved " + root);
        CompoundTag saved = output.buildResult();
        var gone = new ArrayList<Entity>(root.getPassengers());
        gone.add(root);
        gone.forEach(entity -> entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK));
        var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved);
        var loaded = EntityType.loadEntityRecursive(input, level, EntitySpawnReason.LOAD, entity -> entity);
        if (loaded == null) {
            throw helper.assertionException(Component.literal("could not load back " + root));
        }
        level.addFreshEntityWithPassengers(loaded);
        return loaded;
    }

    private static void use(net.minecraft.server.level.ServerPlayer player, Entity horse, boolean sneaking) {
        player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(horse, sneaking, InteractionHand.MAIN_HAND));
    }

    /** As the defense orders a guard to walk somewhere ({@code GuardCommands}): under orders, and the way set. */
    private static void order(GameTestHelper helper, Actor knight, BlockPos relative) {
        knight.followOrdersUntil(helper.getLevel().getGameTime() + 2L * ORDERS_EVERY);
        if (distance(helper, knight, relative) > ARRIVED) {
            var at = helper.absolutePos(relative);
            knight.getNavigation().moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, RUN);
        }
    }

    private static double distance(GameTestHelper helper, Actor knight, BlockPos relative) {
        var at = helper.absolutePos(relative);
        return Math.sqrt(knight.distanceToSqr(at.getX() + 0.5, knight.getY(), at.getZ() + 0.5));
    }

    private static Mob mountOf(GameTestHelper helper, Actor knight) {
        if (knight.getVehicle() instanceof Mob horse && Steeds.isTroopSteed(horse)) {
            return horse;
        }
        throw helper.assertionException(Component.literal("the knight rides no horse of his: " + knight.getVehicle()));
    }

    private static List<Mob> steeds(GameTestHelper helper) {
        return helper.getEntities(EntityType.HORSE).stream().filter(Steeds::isTroopSteed).map(Mob.class::cast).toList();
    }

    private static Actor spawnKnight(GameTestHelper helper, BlockPos relative) {
        helper.assertTrue(executeAt(helper, helper.absolutePos(relative), "citymustgrow debug actor " + KNIGHT) == 1,
                "debug actor should spawn a knight");
        return helper.getEntities(ActorType.get(), relative, 2).stream().findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("no knight spawned at " + relative)));
    }

    private static void buildFloor(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 0, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
    }

    /** A hut of stone, 5 by 5, roofed, its one way in an oak door on its west side, at x 30. */
    private static void buildHut(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(30, 1, 21), new BlockPos(36, 4, 27)).forEach(pos -> {
            boolean wall = pos.getX() == 30 || pos.getX() == 36 || pos.getZ() == 21 || pos.getZ() == 27 || pos.getY() == 4;
            helper.setBlock(pos.immutable(), wall ? Blocks.STONE_BRICKS : Blocks.AIR);
        });
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
        helper.setBlock(new BlockPos(30, 1, 24), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(30, 2, 24), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    /** Actors are persistent: they must go (and their horses with them), or the next batch finds them. */
    private static void cleanUp(GameTestHelper helper, List<? extends Entity> entities) {
        entities.forEach(Entity::discard);
        helper.getEntities(EntityType.ZOMBIE).forEach(Entity::discard);
        steeds(helper).forEach(Entity::discard);
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 4, 47))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
    }
}
