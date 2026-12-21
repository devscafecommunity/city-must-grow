package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.sheet.IdentityTagItem;
import com.devscafe.citymustgrow.common.sheet.SheetBody;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.social.VillagerSocial;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.defense.GuardTactics;
import com.devscafe.citymustgrow.core.progression.Practice;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.social.Conversation;
import com.devscafe.citymustgrow.core.trade.OrderLimiter;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import com.devscafe.citymustgrow.protocol.PlayerSheetView;
import com.devscafe.citymustgrow.protocol.SheetAct;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * The player's character sheet in the world (decision ficha-do-jogador): real actions teach their
 * skills (fighting monsters, a soldier's kill nearby, riding, trading, supervising works, talking),
 * and each perk's effect reaches the system it changes (the player's and the mount's attributes,
 * arrows, a village's guard cap, the market's price, the works' pace, relations), and the server
 * takes only the perks the rules allow.
 */
final class SheetGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final int PEOPLE = 24;
    private static final ResourceId EMERALD = ResourceId.parse("emerald");
    /** A lot big enough for 1.5% of its price to be a whole emerald or more. */
    private static final long LOT = 640;

    private SheetGameTests() {
    }

    private static void floor(GameTestHelper helper, int x, int z) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(x, 0, z)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
    }

    private static ServerPlayer player(GameTestHelper helper, String name, BlockPos relative) {
        var player = GameTestSupport.connectPlayer(helper, name);
        var at = helper.absolutePos(relative);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    /** Gives {@code player} a sheet with each skill at the level given and the perks named. */
    private static Sheet give(GameTestHelper helper, ServerPlayer player, Map<Skill, Integer> levels, List<String> perks) {
        var xp = new EnumMap<Skill, Long>(Skill.class);
        levels.forEach((skill, level) -> xp.put(skill, XpCurve.threshold(level) * 100));
        var sheet = new Sheet(xp, List.of(), Map.of());
        for (var perk : perks) {
            var taking = sheet.take(com.devscafe.citymustgrow.core.progression.PerkTree.DEFAULT, perk);
            helper.assertTrue(taking.verdict() == Sheet.Verdict.OK, "the fixture's perk " + perk + " should be allowed: " + taking.verdict());
            sheet = taking.sheet();
        }
        Sheets.data(helper.getLevel()).put(player.getUUID(), sheet);
        return sheet;
    }

    private static Sheet sheet(GameTestHelper helper, ServerPlayer player) {
        return Sheets.of(helper.getLevel(), player.getUUID());
    }

    private static Village village(GameTestHelper helper, String name, BlockPos center) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(center)), Landscape.PLAINS), name, level.getSeed(),
                level.getGameTime());
        for (int i = 0; i < PEOPLE; i++) {
            village.census().arrive(village.day());
        }
        villages(helper).save(village);
        garrisoned(helper, village);
        return village;
    }

    /**
     * Melee blows and kills on a monster teach combat, an arrow's blow archery; a blow to an animal
     * teaches nothing; a soldier's kill teaches leadership to the player close by. Through the
     * loaders' own damage and death events.
     */
    static void fightingMonstersTeachesCombatArcheryAndLeadership(GameTestHelper helper) {
        floor(helper, 15, 9);
        var level = helper.getLevel();
        var player = player(helper, "sheet-fighter", AT);
        var zombie = helper.spawn(EntityType.ZOMBIE, AT.east(2));
        zombie.setNoAi(true);
        zombie.hurtServer(level, player.damageSources().playerAttack(player), 4);
        long hit = sheet(helper, player).tally(Practice.MELEE_HIT);
        helper.assertTrue(hit > 0 && sheet(helper, player).xp(Skill.COMBAT) == hit,
                "a melee blow on a monster teaches combat a point a point of damage: " + sheet(helper, player));
        zombie.hurtServer(level, player.damageSources().playerAttack(player), 100);
        helper.assertTrue(sheet(helper, player).tally(Practice.MELEE_KILL) == 1, "the kill counts: " + sheet(helper, player));
        long combat = sheet(helper, player).xp(Skill.COMBAT);
        helper.assertTrue(combat >= hit + 10, "a kill teaches ten more: " + combat);

        var cow = helper.spawn(EntityType.COW, AT.west(2));
        cow.setNoAi(true);
        cow.hurtServer(level, player.damageSources().playerAttack(player), 3);
        helper.assertTrue(sheet(helper, player).xp(Skill.COMBAT) == combat, "an animal teaches nothing");

        var target = helper.spawn(EntityType.SKELETON, AT.south(2));
        target.setNoAi(true);
        var arrow = new Arrow(level, player, new ItemStack(Items.ARROW), null);
        target.hurtServer(level, player.damageSources().arrow(arrow, player), 3);
        helper.assertTrue(sheet(helper, player).tally(Practice.ARROW_HIT) > 0 && sheet(helper, player).xp(Skill.ARCHERY) > 0,
                "an arrow's blow teaches archery: " + sheet(helper, player));

        var persona = new com.devscafe.citymustgrow.common.actor.Persona(ResourceId.parse("citymustgrow:test_soldier"), "x", 0,
                Map.of(), 1f, 30, 2, true, Optional.empty());
        var soldier = helper.spawn(ActorType.get(), AT.north(2));
        soldier.setNoAi(true);
        soldier.applyPersona(persona);
        var prey = helper.spawn(EntityType.ZOMBIE, AT.north(3));
        prey.setNoAi(true);
        prey.hurtServer(level, level.damageSources().mobAttack(soldier), 100);
        helper.assertTrue(sheet(helper, player).tally(Practice.TROOP_KILL) == 1 && sheet(helper, player).xp(Skill.LEADERSHIP) == 8,
                "a soldier's kill teaches leadership to the player close by: " + sheet(helper, player));
        List.of(cow, target, soldier).forEach(net.minecraft.world.entity.Entity::discard);
        leave(helper, player);
        helper.succeed();
    }

    /**
     * Perks become modifiers on the player's attributes (damage, attack speed, health, speed), and
     * go away with the system off; health past the lower cap is cut.
     */
    static void perksSetThePlayersAttributesAndGoWithTheSwitch(GameTestHelper helper) {
        var player = player(helper, "sheet-body", AT);
        var mod = CityMustGrow.running().orElseThrow();
        give(helper, player, Map.of(Skill.COMBAT, 5, Skill.ARCHERY, 5), List.of("strong_arm", "thick_skin", "light_step"));
        mod.sheetBody().follow(player);
        var damage = player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(id("melee_damage"));
        helper.assertTrue(damage != null && Math.abs(damage.amount() - 0.10) < 1e-9
                        && damage.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                "Strong Arm: +10% melee damage on the total: " + damage);
        helper.assertTrue(player.getMaxHealth() == 24, "Thick Skin: +4 health, got " + player.getMaxHealth());
        helper.assertTrue(player.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(id("movement_speed")) != null, "Light Step");
        helper.assertTrue(player.getAttribute(Attributes.ATTACK_SPEED).getModifier(id("attack_speed")) == null,
                "a perk not taken sets nothing");
        player.setHealth(24);
        Sheets.enabledBy(level -> false);
        try {
            mod.sheetBody().follow(player);
            helper.assertTrue(player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(id("melee_damage")) == null
                    && player.getMaxHealth() == 20 && player.getHealth() <= 20, "the system off takes every modifier off");
        } finally {
            Sheets.enabledBy(level -> true);
        }
        leave(helper, player);
        helper.succeed();
    }

    private static Identifier id(String effect) {
        return Identifier.fromNamespaceAndPath("citymustgrow", "sheet/" + effect);
    }

    /** The mount runs and jumps by the rider's perks while ridden, the distance ridden teaches riding, and getting off takes it back. */
    static void aMountRunsFasterAndRidingTeaches(GameTestHelper helper) {
        floor(helper, 15, 9);
        var player = player(helper, "sheet-rider", AT);
        var mod = CityMustGrow.running().orElseThrow();
        give(helper, player, Map.of(Skill.RIDING, 5), List.of("gallop", "squire"));
        var horse = helper.spawn(EntityType.HORSE, AT.east(2));
        horse.setNoAi(true);
        helper.assertTrue(player.startRiding(horse, true, false), "the player should mount the horse");
        mod.sheetBody().follow(player);
        var speed = horse.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(id("mount_speed"));
        helper.assertTrue(speed != null && Math.abs(speed.amount() - 0.15) < 1e-9, "Gallop + Squire: +15% mount speed, got " + speed);
        helper.assertTrue(horse.getAttribute(Attributes.JUMP_STRENGTH).getModifier(id("mount_jump")) != null, "Squire: mount jump");
        horse.teleportTo(horse.getX() + 20, horse.getY(), horse.getZ());
        mod.sheetBody().follow(player);
        helper.assertTrue(sheet(helper, player).tally(Practice.RIDDEN_BLOCK) == 20 && sheet(helper, player).xp(Skill.RIDING)
                        == XpCurve.threshold(5) + 5, "twenty blocks ridden teach five points: " + sheet(helper, player));
        player.stopRiding();
        mod.sheetBody().follow(player);
        helper.assertTrue(horse.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(id("mount_speed")) == null,
                "off the horse, its speed is its own again");
        horse.discard();
        leave(helper, player);
        helper.succeed();
    }

    /** An arrow a player shoots flies (and so hits) harder by their arrow damage, once only. */
    static void anArrowFliesFasterByTheArchersPerks(GameTestHelper helper) {
        var level = helper.getLevel();
        var archer = player(helper, "sheet-archer", AT);
        var plain = player(helper, "sheet-plain", AT.east(2));
        give(helper, archer, Map.of(Skill.ARCHERY, 2), List.of("hawk_eye"));
        var shot = new Arrow(level, archer, new ItemStack(Items.ARROW), null);
        shot.setDeltaMovement(1, 0, 0);
        level.addFreshEntity(shot);
        helper.assertTrue(Math.abs(shot.getDeltaMovement().x - 1.1) < 1e-9 && shot.getTags().contains(SheetBody.ARROW_TAG),
                "Hawk Eye: the arrow flies 10% faster, got " + shot.getDeltaMovement());
        SheetBody.loaded(shot);
        helper.assertTrue(Math.abs(shot.getDeltaMovement().x - 1.1) < 1e-9, "never made faster twice");
        var other = new Arrow(level, plain, new ItemStack(Items.ARROW), null);
        other.setDeltaMovement(1, 0, 0);
        level.addFreshEntity(other);
        helper.assertTrue(other.getDeltaMovement().x == 1, "without the perk the arrow is as shot");
        shot.discard();
        other.discard();
        leave(helper, archer, plain);
        helper.succeed();
    }

    /**
     * The player who uses a village's strategist's table commands it: their leadership perks add
     * guards to its cap; another player taking the table takes the command (and their perks) with it.
     */
    static void aCommandersLeadershipRaisesTheGuardCap(GameTestHelper helper) {
        floor(helper, 47, 47);
        var center = new BlockPos(24, 1, 24);
        var village = village(helper, "Mesa do Comandante", center);
        var defense = CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension())
                .orElseThrow().defense();
        var table = center.offset(3, 0, 3);
        helper.setBlock(table, com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.block());
        defense.garrison(helper.absolutePos(table));
        helper.assertTrue(defense.guardCap(village) == 4, "a hamlet with a table fields 4, got " + defense.guardCap(village));
        var leader = player(helper, "sheet-leader", center.offset(2, 0, 2));
        var recruit = player(helper, "sheet-recruit", center.offset(2, 0, 3));
        give(helper, leader, Map.of(Skill.LEADERSHIP, 5), List.of("captain", "commander"));
        var mod = CityMustGrow.running().orElseThrow();
        mod.onStrategistTableUse(leader, helper.absolutePos(table));
        helper.assertTrue(defense.guardCap(village) == 6, "Captain + Commander: two guards more, got " + defense.guardCap(village));
        mod.onStrategistTableUse(recruit, helper.absolutePos(table));
        helper.assertTrue(defense.guardCap(village) == 4, "a commander without the perks: back to 4, got " + defense.guardCap(village));
        helper.assertTrue(defense.guardCap(village) > GuardTactics.ROUND_GUARDS, "the table still counts");
        leave(helper, leader, recruit);
        villages(helper).remove(village.id());
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(47, 1, 47)).forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        helper.succeed();
    }

    /** Every emerald traded at the market teaches trade, and the trade perks better the trader's price bonus. */
    static void tradeTeachesAndItsPerksBetterThePrice(GameTestHelper helper) {
        floor(helper, 15, 9);
        var village = village(helper, "Feira das Perícias", AT);
        village.stockpile().deposit(EMERALD, 500);
        villages(helper).save(village);
        var mod = CityMustGrow.running().orElseThrow();
        mod.markets().limitOrders(new OrderLimiter.Rate(1_000_000, 1));
        var board = AT.offset(1, 0, 1);
        helper.setBlock(board, VillageBoardBlocks.block());
        var trader = player(helper, "sheet-trader", AT.above());
        var haggler = player(helper, "sheet-haggler", AT.above().east());
        give(helper, haggler, Map.of(Skill.TRADE, 2), List.of("haggler"));
        var service = mod.markets().service(helper.getLevel());
        var iron = ResourceId.parse("iron_ingot");
        long plainValue = service.quote(village, new com.devscafe.citymustgrow.core.trade.TraderId(trader.getUUID()), iron, LOT)
                .orElseThrow().sellValue();
        long haggledValue = service.quote(village, new com.devscafe.citymustgrow.core.trade.TraderId(haggler.getUUID()), iron, LOT)
                .orElseThrow().sellValue();
        helper.assertTrue(haggledValue > plainValue, "the haggler is paid more for the same iron: " + haggledValue + " vs " + plainValue);
        int[] bonuses = new int[2];
        var players = List.of(trader, haggler);
        for (int i = 0; i < 2; i++) {
            var player = players.get(i);
            player.getInventory().add(new ItemStack(Items.IRON_INGOT, 64));
            mod.onBoardUse(player, helper.absolutePos(board));
            helper.assertTrue(mod.onBoardMarket(player), "the board opens the market");
            bonuses[i] = mod.markets().showing(player).orElseThrow().bonus();
            mod.markets().onOrder(player, new MarketOrder("minecraft:iron_ingot", true, 0));
        }
        helper.assertTrue(bonuses[0] == 0 && bonuses[1] == 150, "Haggler: +1.5% on the price, got " + bonuses[0] + " / " + bonuses[1]);
        long paid = trader.getInventory().countItem(Items.EMERALD);
        helper.assertTrue(paid > 0 && sheet(helper, trader).tally(Practice.TRADED_EMERALD) == paid
                        && sheet(helper, trader).xp(Skill.TRADE) == 2 * paid,
                "each emerald traded teaches two points: paid " + paid + ", " + sheet(helper, trader));
        players.forEach(player -> mod.markets().onClose(player));
        leave(helper, trader, haggler);
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /** A builder's step supervises: the players close by learn engineering, and the best one's perks set the pace. */
    static void supervisingABuilderTeachesEngineeringAndSpeedsIt(GameTestHelper helper) {
        var level = helper.getLevel();
        var foreman = player(helper, "sheet-foreman", AT);
        var far = player(helper, "sheet-far", AT);
        far.snapTo(foreman.getX() + 20, foreman.getY(), foreman.getZ());
        give(helper, foreman, Map.of(Skill.ENGINEERING, 2), List.of("foreman"));
        var builder = foreman.position().add(3, 0, 0);
        int pace = Sheets.supervise(level, builder);
        helper.assertTrue(pace == 25, "Foreman: the works go 25% faster, got " + pace);
        helper.assertTrue(sheet(helper, foreman).tally(Practice.SUPERVISED_STEP) == 1 && sheet(helper, far).tally(Practice.SUPERVISED_STEP) == 0,
                "only who stands within 16 blocks supervises");
        var pacer = new com.devscafe.citymustgrow.core.progression.Pace();
        int steps = 0;
        for (int i = 0; i < 8; i++) {
            steps += 1 + pacer.extra(Sheets.supervise(level, builder));
        }
        helper.assertTrue(steps == 10, "eight steps supervised at +25% are ten, got " + steps);
        far.snapTo(builder.x, builder.y, builder.z);
        helper.assertTrue(Sheets.supervise(level, builder) == 25, "two supervisors: the best one's pace, not the sum");
        leave(helper, foreman, far);
        helper.succeed();
    }

    /** Relation won teaches speech, and the eloquent win a share more on top. */
    static void theEloquentWinMoreRelation(GameTestHelper helper) {
        floor(helper, 15, 9);
        var village = village(helper, "Vila da Lábia", AT);
        var person = village.census().livingPeople().getFirst();
        var body = GameTestSupport.townsfolk(helper, AT.east(2));
        body.setNoAi(true);
        village.census().bind(person.id(), body.getUUID());
        villages(helper).save(village);
        var plain = player(helper, "sheet-plain-talker", AT);
        var orator = player(helper, "sheet-orator", AT.north());
        give(helper, orator, Map.of(Skill.SPEECH, 10, Skill.TRADE, 7, Skill.COMBAT, 7), List.of("silver_tongue", "persuasive", "orator"));
        var social = CityMustGrow.running().orElseThrow().social();
        social.talk(plain, body, Conversation.Topic.NEWS);
        social.talk(orator, body, Conversation.Topic.NEWS);
        var acquaintances = VillagerSocial.social(helper.getLevel()).of(village.id());
        int gained = acquaintances.of(person.id(), plain.getUUID()).value();
        int eloquent = acquaintances.of(person.id(), orator.getUUID()).value();
        helper.assertTrue(gained > 0, "a first talk should win some relation, got " + gained);
        helper.assertTrue(eloquent == gained + (int) Math.ceil(gained * 0.70),
                "Silver Tongue + Persuasive + Orator: 70% more relation, got " + eloquent + " for " + gained);
        helper.assertTrue(sheet(helper, plain).tally(Practice.RELATION_GAINED) == gained
                        && sheet(helper, plain).xp(Skill.SPEECH) == 4L * gained,
                "each point won teaches four: " + sheet(helper, plain));
        body.discard();
        leave(helper, plain, orator);
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * The identity tag is crafted from a string over an iron ingot; the sheet it opens takes only
     * the perks the rules allow (a tier reached, one of each pair), and a perk taken acts at once.
     */
    static void theSheetTakesOnlyThePerksTheRulesAllow(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var recipe = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, IdentityTagItem.ID));
        helper.assertTrue(recipe.isPresent(), "the identity tag has a recipe");
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, new ItemStack(Items.STRING), ItemStack.EMPTY,
                ItemStack.EMPTY, new ItemStack(Items.IRON_INGOT), ItemStack.EMPTY));
        var crafted = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(crafted.isPresent() && crafted.get().value().assemble(input, helper.getLevel().registryAccess())
                .is(IdentityTagItem.get()), "a string in the middle over an iron ingot makes the tag");

        var player = player(helper, "sheet-chooser", AT);
        var mod = CityMustGrow.running().orElseThrow();
        mod.onSheetAct(player, SheetAct.take("strong_arm"));
        helper.assertTrue(sheet(helper, player).perks().isEmpty(), "no perk before its tier is reached");
        Sheets.practise(player, Practice.MELEE_HIT, XpCurve.threshold(2));
        mod.onSheetAct(player, SheetAct.take("strong_arm"));
        helper.assertTrue(sheet(helper, player).perks().equals(List.of("strong_arm")), "taken once its tier is reached");
        helper.assertTrue(player.getAttribute(Attributes.ATTACK_DAMAGE).getModifier(id("melee_damage")) != null, "and it acts at once");
        mod.onSheetAct(player, SheetAct.take("quick_hand"));
        mod.onSheetAct(player, SheetAct.take("no_such_perk"));
        helper.assertTrue(sheet(helper, player).perks().equals(List.of("strong_arm")), "one of each pair, and nothing unknown");
        var view = mod.sheetView(player);
        var states = new java.util.HashMap<String, PlayerSheetView.State>();
        view.perks().forEach(line -> states.put(line.id(), line.state()));
        helper.assertTrue(states.get("strong_arm") == PlayerSheetView.State.TAKEN && states.get("quick_hand") == PlayerSheetView.State.EXCLUDED
                        && states.get("thick_skin") == PlayerSheetView.State.LOCKED && view.perks().size() == 35
                        && view.skills().size() == Skill.values().length && view.points() == 0,
                "the sheet shows each perk as it stands: " + states);
        leave(helper, player);
        helper.succeed();
    }
}
