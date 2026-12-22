package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.formation.Deployment;
import com.devscafe.citymustgrow.core.formation.Ground;
import com.devscafe.citymustgrow.core.formation.Point;
import com.devscafe.citymustgrow.core.formation.Post;
import com.devscafe.citymustgrow.core.formation.Soldier;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationCommand.Group;
import com.devscafe.citymustgrow.protocol.FormationCommand.Order;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;

/**
 * The formations in the world (decision formacoes): a retinue ordered to hold forms its line where
 * the player stood and holds it when the player walks off; a shield wall keeps its shields up and
 * archers told to hold fire keep their bows down until told to fire at will; holding men let a far
 * foe be and charge it when told; a knight told to dismount gets off and stays off until told to mount.
 */
final class FormationGameTests {

    static final ResourceId FOOTMAN = ResourceId.parse("citymustgrow:troop/plains/footman");
    static final ResourceId ARCHER = ResourceId.parse("citymustgrow:troop/plains/archer");
    static final ResourceId KNIGHT = ResourceId.parse("citymustgrow:troop/plains/knight");
    /** Closer than this to his post a man stands at it (a walk ends at the middle of a block). */
    private static final double AT_POST = 1.6;

    private FormationGameTests() {
    }

    /** The test box's middle, on its floor. */
    private static BlockPos middle(GameTestHelper helper) {
        var a = helper.absolutePos(new BlockPos(2, 1, 2));
        var b = helper.absolutePos(new BlockPos(21, 1, 21));
        return new BlockPos((a.getX() + b.getX()) / 2, a.getY(), (a.getZ() + b.getZ()) / 2);
    }

    /** A captain standing at {@code at}, facing south, with {@code retinue} following him, their bodies given. */
    private static ServerPlayer captain(GameTestHelper helper, String name, BlockPos at, Retinue retinue) {
        var player = GameTestSupport.connectPlayer(helper, name);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        Taverns.data(helper.getLevel()).put(player.getUUID(), retinue);
        CityMustGrow.running().orElseThrow().taverns().follow(player);
        return player;
    }

    private static List<Actor> bodies(ServerPlayer player) {
        return CityMustGrow.running().orElseThrow().taverns().bodies().of(player.getUUID());
    }

    private static Actor body(ServerPlayer player, String member) {
        return CityMustGrow.running().orElseThrow().taverns().bodies().body(player.getUUID(), member).orElseThrow();
    }

    private static void order(ServerPlayer player, Group group, Order order) {
        CityMustGrow.running().orElseThrow().warband().onCommand(player, new FormationCommand(group, order));
    }

    /** Where each of {@code player}'s men should stand, as the core lays them out. */
    private static List<Post> posts(ServerPlayer player, Retinue retinue) {
        var mod = CityMustGrow.running().orElseThrow();
        var soldiers = retinue.members().stream().map(member -> new Soldier(member.id(),
                com.devscafe.citymustgrow.common.formation.TroopClasses.of(mod.personas(), body(player, member.id())))).toList();
        return Deployment.of(mod.warband().orders(player.getUUID()), soldiers,
                new Ground(new Point(player.getX(), player.getY(), player.getZ()), player.getYRot()));
    }

    private static double fromPost(Actor body, Post post) {
        return Math.hypot(body.getX() - post.at().x(), body.getZ() - post.at().z());
    }

    private static String report(ServerPlayer player, Retinue retinue) {
        return posts(player, retinue).stream().map(post -> post.id() + " " + String.format(java.util.Locale.ROOT, "%.1f",
                fromPost(body(player, post.id()), post))).toList().toString();
    }

    /**
     * How each of {@code player}'s men stands, for a facing that failed: where he looks, where he is,
     * whether he is on the move and what he is after. The angles alone do not say why one man turned.
     */
    private static String stances(ServerPlayer player) {
        return bodies(player).stream().map(FormationGameTests::stance).toList().toString();
    }

    private static String stance(Actor body) {
        var after = Optional.ofNullable(body.getTarget())
                .map(foe -> String.format(Locale.ROOT, "after a %s %.1f away", foe.getType().toShortString(), body.distanceTo(foe)))
                .orElse("after no one");
        return String.format(Locale.ROOT, "%d at %.1f,%.1f %s %s", (int) body.getYRot(), body.getX(), body.getZ(),
                body.getNavigation().isInProgress() ? "walking" : "standing", after);
    }

    private static boolean allAtPosts(ServerPlayer player, Retinue retinue, double within) {
        return posts(player, retinue).stream().allMatch(post -> fromPost(body(player, post.id()), post) < within);
    }

    /**
     * A husk that stands still and takes a long time to kill: a foe the troops see as one (an
     * invulnerable mob is no one's target), that does not burn at noon.
     */
    private static Husk dummy(GameTestHelper helper, BlockPos at) {
        var husk = EntityType.HUSK.create(helper.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        husk.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
        husk.setNoAi(true);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(DUMMY_HEALTH);
        husk.setHealth(DUMMY_HEALTH);
        husk.setPersistenceRequired();
        helper.getLevel().addFreshEntity(husk);
        return husk;
    }

    private static final float DUMMY_HEALTH = 1000;
    /** A man holding keeps within this of his post. */
    private static final double STRAY = 2.5;
    /** Shoulder to shoulder, men jostle: a shield wall's posts are a block apart. */
    private static final double AT_TIGHT_POST = 2.0;

    /**
     * Four footmen told to hold where the player stands form a line there, facing his way, a step and a
     * half apart; the player walks off and they keep it.
     */
    static void aRetinueOrderedToHoldFormsALineAndHoldsIt(GameTestHelper helper) {
        var middle = middle(helper);
        var stand = middle.offset(0, 0, -5);
        var retinue = Retinue.NONE.hire(FOOTMAN, 4, 2, Taverns.today(helper.getLevel()));
        var player = captain(helper, "captain", stand, retinue);
        order(player, Group.ALL, Order.HOLD);
        player.snapTo(middle.getX() + 6.5, middle.getY(), middle.getZ() + 6.5, 90, 0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(allAtPosts(player, retinue, AT_POST), "they form the line: " + report(player, retinue)))
                .thenIdle(60)
                .thenExecute(() -> {
                    var posts = posts(player, retinue);
                    // The line where he stood, facing south, ten abreast at most: one rank of four.
                    helper.assertTrue(posts.stream().allMatch(post -> Math.abs(post.at().z() - (stand.getZ() + 0.5)) < 1e-6),
                            "one rank where he stood: " + posts);
                    helper.assertTrue(allAtPosts(player, retinue, AT_POST), "they hold it after he left: " + report(player, retinue));
                    helper.assertTrue(bodies(player).stream().allMatch(body -> Math.abs(Mth.wrapDegrees(body.getYRot())) < 20),
                            "facing his way: " + stances(player));
                    helper.assertTrue(bodies(player).stream().allMatch(body -> body.distanceTo(player) > 6),
                            "and they did not follow him");
                    TavernGameTests.leave(helper, player);
                })
                .thenSucceed();
    }

    /**
     * Footmen in a shield wall keep their shields up with no foe near; an archer told to hold fire
     * keeps his bow down with a zombie in range, and draws when told to fire at will.
     */
    static void aShieldWallKeepsShieldsUpAndHoldFireKeepsBowsDown(GameTestHelper helper) {
        var middle = middle(helper);
        var stand = middle.offset(0, 0, -4);
        long today = Taverns.today(helper.getLevel());
        var retinue = Retinue.NONE.hire(FOOTMAN, 2, 2, today).hire(ARCHER, 1, 2, today);
        var player = captain(helper, "shieldwall", stand, retinue);
        order(player, Group.ALL, Order.HOLD);
        order(player, Group.INFANTRY, Order.SHIELD_WALL);
        order(player, Group.RANGED, Order.HOLD_FIRE);
        player.snapTo(middle.getX() + 7.5, middle.getY(), middle.getZ() - 6.5, 0, 0);
        var footmen = List.of("m0", "m1");
        var zombie = new Husk[1];
        var drew = new AtomicBoolean();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(allAtPosts(player, retinue, AT_TIGHT_POST), "they form up: " + report(player, retinue)))
                .thenIdle(10)
                .thenExecute(() -> {
                    for (var id : footmen) {
                        var footman = body(player, id);
                        helper.assertTrue(footman.isUsingItem() && footman.getUsedItemHand() == InteractionHand.OFF_HAND,
                                id + " holds his shield up in the wall, no foe near");
                    }
                    zombie[0] = dummy(helper, stand.offset(0, 0, 5));
                })
                .thenExecuteFor(80, () -> drew.compareAndSet(false, body(player, "m2").isUsingItem()))
                .thenExecute(() -> {
                    helper.assertFalse(drew.get(), "told to hold fire, the archer never draws at the zombie in range");
                    order(player, Group.RANGED, Order.FIRE_AT_WILL);
                })
                .thenWaitUntil(() -> helper.assertTrue(body(player, "m2").isUsingItem(), "told to fire at will, he draws"))
                .thenExecute(() -> {
                    zombie[0].discard();
                    TavernGameTests.leave(helper, player);
                })
                .thenSucceed();
    }

    /** Holding footmen let a zombie fourteen blocks ahead be and keep their places; told to charge, they run at it. */
    static void holdingMenLetAFarFoeBeAndChargeItWhenTold(GameTestHelper helper) {
        var middle = middle(helper);
        var stand = middle.offset(0, 0, -6);
        var retinue = Retinue.NONE.hire(FOOTMAN, 2, 2, Taverns.today(helper.getLevel()));
        var player = captain(helper, "charger", stand, retinue);
        order(player, Group.ALL, Order.HOLD);
        player.snapTo(middle.getX() + 7.5, middle.getY(), middle.getZ() - 7.5, 0, 0);
        var zombie = dummy(helper, stand.offset(0, 0, 14));
        var strayed = new double[1];
        var eyed = new AtomicBoolean();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(allAtPosts(player, retinue, AT_POST), "they form up: " + report(player, retinue)))
                .thenExecuteFor(80, () -> {
                    eyed.compareAndSet(false, bodies(player).stream().anyMatch(body -> body.getTarget() == zombie));
                    posts(player, retinue).forEach(post -> strayed[0] = Math.max(strayed[0], fromPost(body(player, post.id()), post)));
                })
                .thenExecute(() -> {
                    helper.assertFalse(eyed.get(), "holding, none of them takes the far foe for a target");
                    helper.assertTrue(strayed[0] < STRAY, "they keep their places, the foe far: strayed " + strayed[0]);
                    order(player, Group.ALL, Order.CHARGE);
                })
                .thenWaitUntil(() -> helper.assertTrue(bodies(player).stream().allMatch(body -> body.distanceTo(zombie) < 3),
                        "told to charge, they run at it: " + bodies(player).stream().map(body -> (int) body.distanceTo(zombie)).toList()))
                .thenExecute(() -> {
                    zombie.discard();
                    TavernGameTests.leave(helper, player);
                })
                .thenSucceed();
    }

    /** A knight in the retinue rides; told to dismount he gets off and stays off; told to mount he is back in the saddle. */
    static void aKnightToldToDismountGetsOffAndBackOnWhenToldToMount(GameTestHelper helper) {
        var middle = middle(helper);
        var retinue = Retinue.NONE.hire(KNIGHT, 1, 2, Taverns.today(helper.getLevel()));
        var player = captain(helper, "rider", middle.offset(0, 0, 4), retinue);
        var stayedOff = new AtomicBoolean(true);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(body(player, "m0").isPassenger(), "the knight gets his horse and rides"))
                .thenExecute(() -> order(player, Group.CAVALRY, Order.DISMOUNT))
                .thenWaitUntil(() -> helper.assertTrue(!body(player, "m0").isPassenger(), "told to dismount, he gets off"))
                .thenExecuteFor(100, () -> stayedOff.compareAndSet(true, !body(player, "m0").isPassenger()))
                .thenExecute(() -> {
                    helper.assertTrue(stayedOff.get(), "and he stays off, his horse beside him");
                    order(player, Group.CAVALRY, Order.MOUNT);
                })
                .thenWaitUntil(() -> helper.assertTrue(body(player, "m0").isPassenger(), "told to mount, he is back in the saddle"))
                .thenExecute(() -> TavernGameTests.leave(helper, player))
                .thenSucceed();
    }
}
