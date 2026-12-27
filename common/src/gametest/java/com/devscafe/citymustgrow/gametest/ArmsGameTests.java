package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.arms.Armouries;
import com.devscafe.citymustgrow.common.arms.ArmsBody;
import com.devscafe.citymustgrow.common.arms.LongbowItem;
import com.devscafe.citymustgrow.common.arms.ThrownJavelin;
import com.devscafe.citymustgrow.common.arms.WeaponItems;
import com.devscafe.citymustgrow.common.arms.WeaponStats;
import com.devscafe.citymustgrow.common.arms.WeaponTags;
import com.devscafe.citymustgrow.core.arms.Armoury;
import com.devscafe.citymustgrow.core.arms.Arms;
import com.devscafe.citymustgrow.core.arms.Grip;
import com.devscafe.citymustgrow.core.arms.Hold;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.devscafe.citymustgrow.core.arms.Weapon;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;

/**
 * Weapons and the two hands in the world (decision armas-e-maos): the items made from the table and
 * crafted, the tags that say which is which, blows that teach the weapon's proficiency (through the
 * loaders' own damage and death events), the off hand's strike, the effects worn on the body and an
 * encumbered two-handed weapon, the shield taught by what it stops, faster shots, and the tab's view.
 */
final class ArmsGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);

    private ArmsGameTests() {
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
        var player = GameTestSupport.connectPlayer(helper, name);
        var at = helper.absolutePos(AT);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
    }

    private static ItemStack weapon(String id) {
        return new ItemStack(WeaponItems.get(id));
    }

    private static Arms arms(GameTestHelper helper, ServerPlayer player) {
        return Armouries.of(helper.getLevel(), player.getUUID());
    }

    private static void give(GameTestHelper helper, ServerPlayer player, Map<Proficiency, Integer> levels) {
        var xp = new EnumMap<Proficiency, Long>(Proficiency.class);
        levels.forEach((proficiency, level) -> xp.put(proficiency, XpCurve.threshold(level) * 100));
        Armouries.data(helper.getLevel()).put(player.getUUID(), new Arms(xp));
    }

    private static AttributeModifier modifier(ServerPlayer player, net.minecraft.core.Holder<Attribute> attribute, String effect) {
        return player.getAttribute(attribute).getModifier(Identifier.fromNamespaceAndPath("citymustgrow", "arms/" + effect));
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    /** Each weapon of the table is an item with the table's numbers in its components, the tags say which is which, and recipes make them. */
    static void weaponsAreMadeFromTheTableAndCrafted(GameTestHelper helper) {
        helper.assertTrue(WeaponItems.items().size() == 14, "fourteen weapons, got " + WeaponItems.items().size());
        helper.assertTrue(near(WeaponStats.damage(weapon("arming_sword")), 6) && near(WeaponStats.speed(weapon("arming_sword")), 1.6),
                "the arming sword is the iron sword's yardstick: " + WeaponStats.damage(weapon("arming_sword")));
        helper.assertTrue(near(WeaponStats.damage(weapon("war_hammer")), 10), "the war hammer hits for 10");
        var reach = weapon("pike").get(DataComponents.ATTACK_RANGE);
        helper.assertTrue(reach != null && reach.maxRange() == 5f && reach.minRange() == 2f, "the pike reaches 5 and not closer than 2: " + reach);
        helper.assertTrue(weapon("arming_sword").get(DataComponents.ATTACK_RANGE) == null, "a sword reaches as a hand does");
        helper.assertTrue(weapon("dagger").get(DataComponents.SWING_ANIMATION) != null, "the dagger stabs");
        var weaponComponent = weapon("war_hammer").get(DataComponents.WEAPON);
        helper.assertTrue(weaponComponent != null && weaponComponent.disableBlockingForSeconds() == 5f, "the hammer knocks a shield down 5 s");
        BlocksAttacks round = weapon("round_shield").get(DataComponents.BLOCKS_ATTACKS);
        BlocksAttacks tower = weapon("tower_shield").get(DataComponents.BLOCKS_ATTACKS);
        helper.assertTrue(round != null && tower != null && round.blockDelaySeconds() < tower.blockDelaySeconds(),
                "the round shield rises faster than the tower shield");
        // The first person raises only vanilla's ShieldItem as a shield: any other blocking item gets the
        // old sword-block turn of the hand, which takes a shield's model out of the view.
        var notShields = Armoury.DEFAULT.weapons().stream().filter(weapon -> weapon.grip() == Grip.SHIELD).map(Weapon::id)
                .filter(id -> !(WeaponItems.get(id) instanceof ShieldItem)).toList();
        helper.assertTrue(notShields.isEmpty(), "every shield of the table should be a vanilla ShieldItem, these are not: " + notShields);
        helper.assertTrue(WeaponItems.get("longbow") instanceof LongbowItem, "the longbow is a bow of its own");
        helper.assertTrue(weapon("javelin").getMaxStackSize() == 4, "javelins stack by four");

        helper.assertTrue(WeaponTags.hold(weapon("pike")).equals(Hold.of(Proficiency.POLEARM, Grip.TWO_HANDS)), "a pike: polearm, both hands");
        helper.assertTrue(WeaponTags.hold(new ItemStack(Items.IRON_SWORD)).equals(Hold.of(Proficiency.ONE_HANDED, Grip.ONE_HAND)),
                "a vanilla sword is one-handed");
        helper.assertTrue(WeaponTags.hold(new ItemStack(Items.SHIELD)).equals(Hold.of(Proficiency.SHIELD, Grip.SHIELD)), "the vanilla shield");
        helper.assertTrue(WeaponTags.hold(new ItemStack(Items.CROSSBOW)).grip() == Grip.RANGED, "the crossbow shoots");
        helper.assertTrue(WeaponTags.hold(new ItemStack(Items.TORCH)).equals(Hold.ITEM) && WeaponTags.hold(ItemStack.EMPTY).equals(Hold.EMPTY),
                "a torch is no weapon, an empty hand is empty");

        var server = helper.getLevel().getServer();
        for (var entry : WeaponItems.all()) {
            helper.assertTrue(server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, entry.key().identifier())).isPresent(),
                    "a recipe for " + entry.key().identifier());
        }
        var iron = new ItemStack(Items.IRON_INGOT);
        var stick = new ItemStack(Items.STICK);
        var input = CraftingInput.of(3, 3, List.of(iron, iron, iron, iron, stick, iron, ItemStack.EMPTY, stick, ItemStack.EMPTY));
        var crafted = server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(crafted.isPresent() && crafted.get().value().assemble(input, helper.getLevel().registryAccess())
                .is(WeaponItems.get("war_hammer")), "five iron in a T over two sticks make the war hammer");
        helper.succeed();
    }

    /** A blow on a monster teaches the proficiency of the weapon in hand, a kill ten more; a shot its bow's, a throw throwing; an animal nothing. */
    static void aBlowTeachesTheWeaponsProficiencyAndAKillMore(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "arms-fighter");
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon("pike"));
        var zombie = helper.spawn(EntityType.ZOMBIE, AT.east(2));
        zombie.setNoAi(true);
        zombie.hurtServer(level, player.damageSources().playerAttack(player), 4);
        helper.assertTrue(arms(helper, player).xp(Proficiency.POLEARM) == 4 && arms(helper, player).xp(Proficiency.ONE_HANDED) == 0,
                "a pike's blow teaches polearms a point a point: " + arms(helper, player));
        zombie.hurtServer(level, player.damageSources().playerAttack(player), 100);
        helper.assertTrue(arms(helper, player).xp(Proficiency.POLEARM) >= 4 + 10, "the kill teaches ten more: " + arms(helper, player));

        var cow = helper.spawn(EntityType.COW, AT.west(2));
        cow.setNoAi(true);
        long before = arms(helper, player).xp(Proficiency.POLEARM);
        cow.hurtServer(level, player.damageSources().playerAttack(player), 3);
        helper.assertTrue(arms(helper, player).xp(Proficiency.POLEARM) == before, "an animal teaches nothing");

        var target = helper.spawn(EntityType.SKELETON, AT.south(2));
        target.setNoAi(true);
        var arrow = new Arrow(level, player, new ItemStack(Items.ARROW), new ItemStack(Items.CROSSBOW));
        target.hurtServer(level, player.damageSources().arrow(arrow, player), 3);
        helper.assertTrue(arms(helper, player).xp(Proficiency.CROSSBOW) == 3 && arms(helper, player).xp(Proficiency.BOW) == 0,
                "a bolt teaches crossbows: " + arms(helper, player));
        var javelin = new ThrownJavelin(level, player, weapon("javelin"), 6);
        target.invulnerableTime = 0;
        target.hurtServer(level, player.damageSources().trident(javelin, player), 2);
        helper.assertTrue(arms(helper, player).xp(Proficiency.THROWING) == 2, "a javelin teaches throwing: " + arms(helper, player));
        List.of(cow, target).forEach(net.minecraft.world.entity.Entity::discard);
        leave(helper, player);
        helper.succeed();
    }

    /** A one-handed weapon in each hand: the off hand strikes the same target a few ticks after the main hand, once per its interval. */
    static void twoSwordsStrikeWithTheOffHand(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "arms-dual");
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon("arming_sword"));
        player.setItemInHand(InteractionHand.OFF_HAND, weapon("dagger"));
        // A spider: no armor, and it does not burn in the sun.
        var spider = helper.spawn(EntityType.SPIDER, AT.east(2));
        spider.setNoAi(true);
        spider.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
        spider.setHealth(20);
        var body = CityMustGrow.running().orElseThrow().armsBody();
        int pendingBefore = body.strikesPending();
        spider.hurtServer(level, player.damageSources().playerAttack(player), 1);
        helper.assertTrue(body.strikesPending() == pendingBefore + 1, "the main hand's blow calls the off hand's");
        spider.invulnerableTime = 0;
        spider.hurtServer(level, player.damageSources().playerAttack(player), 1);
        helper.assertTrue(body.strikesPending() == pendingBefore + 1, "but not twice within the dagger's interval");
        helper.runAfterDelay(8, () -> {
            float expected = 20 - 1 - 1 - 4 * 0.40f;
            helper.assertTrue(Math.abs(spider.getHealth() - expected) < 1e-3,
                    "the dagger struck for 40% of its 4 at level 0: health " + spider.getHealth() + ", expected " + expected);
            helper.assertTrue(player.getOffhandItem().getDamageValue() == 1, "the dagger wears");
            helper.assertTrue(arms(helper, player).xp(Proficiency.ONE_HANDED) == 1 + 1 + 2,
                    "both hands teach one-handed (1 + 1 + the strike's 1.6 rounded): " + arms(helper, player));
            helper.assertTrue(body.strikesPending() == pendingBefore, "nothing left to fall");
            spider.discard();
            leave(helper, player);
            helper.succeed();
        });
    }

    /**
     * The proficiencies of what is wielded are worn as modifiers; a two-handed weapon with something
     * in the off hand is encumbered and its shield does not block; the switch off takes it all off.
     */
    static void proficienciesSetTheBodyAndATwoHandedWeaponIsEncumbered(GameTestHelper helper) {
        var player = player(helper, "arms-body");
        var mod = CityMustGrow.running().orElseThrow();
        give(helper, player, Map.of(Proficiency.ONE_HANDED, 20, Proficiency.SHIELD, 20));
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon("arming_sword"));
        player.setItemInHand(InteractionHand.OFF_HAND, weapon("heater_shield"));
        mod.armsBody().follow(player);
        var speed = modifier(player, Attributes.ATTACK_SPEED, "attack_speed");
        helper.assertTrue(speed != null && near(speed.amount(), 0.10) && speed.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL,
                "one-handed 20: +10% attack speed: " + speed);
        var armor = modifier(player, Attributes.ARMOR, "armor");
        helper.assertTrue(armor != null && near(armor.amount(), 3), "shield 20: +3 armor: " + armor);
        var steady = modifier(player, Attributes.KNOCKBACK_RESISTANCE, "knockback_resistance");
        helper.assertTrue(steady != null && near(steady.amount(), 0.30), "shield 20: +30% knockback resistance: " + steady);

        player.setItemInHand(InteractionHand.MAIN_HAND, weapon("longsword"));
        mod.armsBody().follow(player);
        speed = modifier(player, Attributes.ATTACK_SPEED, "attack_speed");
        var damage = modifier(player, Attributes.ATTACK_DAMAGE, "melee_damage");
        helper.assertTrue(speed != null && near(speed.amount(), -0.40) && damage != null && near(damage.amount(), -0.20),
                "a novice's longsword with a shield: -10% and -30% speed, -20% damage: " + speed + " / " + damage);
        helper.assertTrue(modifier(player, Attributes.ARMOR, "armor") == null, "an encumbered shield gives nothing");
        player.startUsingItem(InteractionHand.OFF_HAND);
        helper.assertTrue(player.isUsingItem(), "the shield is raised");
        mod.armsBody().tick(helper.getLevel().getServer());
        helper.assertTrue(!player.isUsingItem(), "a two-handed weapon keeps the shield from blocking");

        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        mod.armsBody().follow(player);
        speed = modifier(player, Attributes.ATTACK_SPEED, "attack_speed");
        helper.assertTrue(speed != null && near(speed.amount(), -0.10) && modifier(player, Attributes.ATTACK_DAMAGE, "melee_damage") == null,
                "the longsword alone: only the novice's -10%: " + speed);

        Armouries.enabledBy(level -> false);
        try {
            mod.armsBody().follow(player);
            helper.assertTrue(modifier(player, Attributes.ATTACK_SPEED, "attack_speed") == null, "the system off takes every modifier off");
        } finally {
            Armouries.enabledBy(level -> true);
        }
        leave(helper, player);
        helper.succeed();
    }

    /** A shield that stops a blow teaches shields a point a point stopped, read from the vanilla statistic. */
    static void aShieldTeachesByTheDamageItStops(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "arms-shield");
        var mod = CityMustGrow.running().orElseThrow();
        var shield = weapon("round_shield");
        var blocks = shield.get(DataComponents.BLOCKS_ATTACKS);
        shield.set(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(0f, blocks.disableCooldownScale(), blocks.damageReductions(),
                blocks.itemDamage(), blocks.bypassedBy(), blocks.blockSound(), blocks.disableSound()));
        player.setItemSlot(EquipmentSlot.OFFHAND, shield);
        mod.armsBody().follow(player);
        player.setYRot(-90);
        player.setYHeadRot(-90);
        player.startUsingItem(InteractionHand.OFF_HAND);
        float health = player.getHealth();
        // A blow from the east, where the player looks, by no one: it does not scale with the difficulty
        // (generic damage would go through any shield).
        var generic = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.MOB_ATTACK);
        player.hurtServer(level, new DamageSource(generic, player.position().add(2, 0, 0)), 10);
        helper.assertTrue(player.getHealth() < health && player.getHealth() > health - 10,
                "the round shield stops 80%, not all: " + health + " -> " + player.getHealth());
        mod.armsBody().follow(player);
        helper.assertTrue(arms(helper, player).xp(Proficiency.SHIELD) == 8, "eight points stopped teach eight: " + arms(helper, player));
        leave(helper, player);
        helper.succeed();
    }

    /** A shot flies faster by its weapon's proficiency, once only; a crossbow's bolt by crossbows, a javelin by throwing. */
    static void aShotFliesFasterByItsWeaponsProficiency(GameTestHelper helper) {
        var level = helper.getLevel();
        var archer = player(helper, "arms-archer");
        give(helper, archer, Map.of(Proficiency.BOW, 20, Proficiency.THROWING, 10));
        var arrow = new Arrow(level, archer, new ItemStack(Items.ARROW), weapon("longbow"));
        arrow.setDeltaMovement(1, 0, 0);
        level.addFreshEntity(arrow);
        helper.assertTrue(near(arrow.getDeltaMovement().x, 1.15) && arrow.getTags().contains(ArmsBody.SHOT_TAG),
                "bows 20: the longbow's arrow flies 15% faster: " + arrow.getDeltaMovement());
        ArmsBody.loaded(arrow);
        helper.assertTrue(near(arrow.getDeltaMovement().x, 1.15), "never twice");
        var bolt = new Arrow(level, archer, new ItemStack(Items.ARROW), new ItemStack(Items.CROSSBOW));
        bolt.setDeltaMovement(1, 0, 0);
        level.addFreshEntity(bolt);
        helper.assertTrue(bolt.getDeltaMovement().x == 1, "crossbows 0: the bolt as shot");
        var javelin = new ThrownJavelin(level, archer, weapon("javelin"), 6);
        javelin.setDeltaMovement(1, 0, 0);
        level.addFreshEntity(javelin);
        helper.assertTrue(near(javelin.getDeltaMovement().x, 1.10), "throwing 10: the javelin flies 10% faster: " + javelin.getDeltaMovement());
        List.of(arrow, bolt, javelin).forEach(net.minecraft.world.entity.Entity::discard);
        leave(helper, archer);
        helper.succeed();
    }

    /**
     * A shield painted with a village's (or family's) crest keeps it: same owner, same pattern and
     * colour every time, and the real vanilla {@code minecraft:banner_patterns} component carries it
     * (armas-e-maos: "suporte a brasões no escudo"): the record of whose shield it is.
     */
    static void aShieldCanCarryAVillageCrest(GameTestHelper helper) {
        var level = helper.getLevel();
        var patterns = level.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        var crest = com.devscafe.citymustgrow.core.arms.Crest.of("Alder's Reach");

        var first = com.devscafe.citymustgrow.common.arms.ShieldCrests.apply(weapon("heater_shield"), crest, patterns);
        var second = com.devscafe.citymustgrow.common.arms.ShieldCrests.apply(weapon("heater_shield"), com.devscafe.citymustgrow.core.arms.Crest.of("Alder's Reach"),
                patterns);
        var elsewhere = com.devscafe.citymustgrow.common.arms.ShieldCrests.apply(weapon("heater_shield"), com.devscafe.citymustgrow.core.arms.Crest.of("Oakford"),
                patterns);

        var layers = first.get(DataComponents.BANNER_PATTERNS);
        helper.assertTrue(layers != null && !layers.layers().isEmpty(), "the shield carries a crest: " + layers);
        helper.assertTrue(first.get(DataComponents.BANNER_PATTERNS).equals(second.get(DataComponents.BANNER_PATTERNS)),
                "the same village always gets the same crest");
        helper.assertTrue(!first.get(DataComponents.BANNER_PATTERNS).equals(elsewhere.get(DataComponents.BANNER_PATTERNS)),
                "a different village usually gets a different crest");
        helper.succeed();
    }

    /** The tab's view: seven proficiencies with now and next, and the hands and stance as they are. */
    static void theArmsViewShowsTheProficienciesAndTheHands(GameTestHelper helper) {
        var player = player(helper, "arms-viewer");
        give(helper, player, Map.of(Proficiency.TWO_HANDED, 20));
        player.setItemInHand(InteractionHand.MAIN_HAND, weapon("short_sword"));
        player.setItemInHand(InteractionHand.OFF_HAND, weapon("dagger"));
        var view = CityMustGrow.running().orElseThrow().armsView(player);
        helper.assertTrue(view.lines().size() == 7 && view.lines().getFirst().proficiency().equals("one_handed"), "seven, one-handed first");
        var one = view.lines().getFirst();
        helper.assertTrue(one.level() == 0 && one.now().stream().anyMatch(bonus -> bonus.effect().equals("off_hand_share") && bonus.value() == 40)
                && one.next().stream().anyMatch(bonus -> bonus.effect().equals("off_hand_share") && bonus.value() == 41), "now 40%, next 41%: " + one);
        var two = view.lines().get(1);
        helper.assertTrue(two.level() == 20 && two.next().isEmpty() && two.span() == 0, "two-handed mastered: " + two);
        var hands = view.hands();
        helper.assertTrue(hands.mainItem().equals("citymustgrow:short_sword") && hands.offProficiency().equals("one_handed")
                && hands.offHandStrike() && !hands.encumbered(), "the hands as they are: " + hands);
        leave(helper, player);
        helper.succeed();
    }

    /**
     * Playtest 2026-12-26: a table full of weapons too worn to be told apart by their looks alone
     * (the same plain iron sprite for every material) crowded the weapons' tab, next to the forge's
     * properly crafted ones. The plain set's melee weapons, bow and javelin (its own design still to
     * come) are no longer offered there; its shields still are (nothing else gives one of each kind).
     */
    static void thePlainIronMeleeBowAndJavelinAreGoneFromTheWeaponsTabButItsShieldsAreNot(GameTestHelper helper) {
        var shields = com.devscafe.citymustgrow.common.arms.WeaponItems.shields();
        helper.assertTrue(shields.size() == 4, "the table's four shields, got " + shields.size());
        var tab = com.devscafe.citymustgrow.common.item.CreativeTabs.WEAPONS.contents().stream()
                .map(net.minecraft.world.item.ItemStack::getItem).toList();
        helper.assertTrue(shields.stream().allMatch(tab::contains), "the weapons' tab should still offer every shield of the plain set");
        for (var gone : List.of("dagger", "short_sword", "arming_sword", "flanged_mace", "longsword", "war_hammer", "halberd", "pike",
                "longbow", "javelin")) {
            helper.assertTrue(!tab.contains(weapon(gone).getItem()), "the weapons' tab should no longer offer the plain " + gone);
        }
        helper.succeed();
    }

    /**
     * Playtest 2026-12-26: the fletcher's bows (decision arco-e-flecheiro, phase 1) differ by their
     * stave's wood alone, the way the longbow already differs from the vanilla bow: the ash bow
     * reaches its own full draw sooner (18 ticks) but weaker (power 3.0), the yew war bow later
     * (30 ticks) but stronger (power 3.6). Held the same 20 ticks, the ash bow (already at its own
     * full draw) sends the arrow faster than the yew bow (still only two thirds drawn); held each
     * to its own full draw, the yew bow sends it faster.
     */
    static void aYewWarBowSendsAnArrowFasterThanAnAshBowOnceEachIsFullyDrawn(GameTestHelper helper) {
        var archer = player(helper, "arms-fletching");
        archer.getInventory().setItem(1, new ItemStack(Items.ARROW, 64));
        var ash = com.devscafe.citymustgrow.common.arms.BowItems.get("ash");
        var yew = com.devscafe.citymustgrow.common.arms.BowItems.get("yew");
        float ashAt20 = shoot(helper, archer, ash, 20);
        float yewAt20 = shoot(helper, archer, yew, 20);
        helper.assertTrue(ashAt20 > yewAt20,
                "at 20 ticks the ash bow (full at 18) should fly faster than the yew bow (full at 30): " + ashAt20 + " vs " + yewAt20);
        float ashFull = shoot(helper, archer, ash, 18);
        float yewFull = shoot(helper, archer, yew, 30);
        helper.assertTrue(yewFull > ashFull,
                "fully drawn, the yew bow's higher power should fly faster than the ash bow's: " + yewFull + " vs " + ashFull);
        leave(helper, archer);
        helper.succeed();
    }

    /**
     * Decision arco-e-flecheiro, section 8: a bow of ours is strung and worked its own way, not just
     * the stave's. A masterwork yew bow strung in silk flies faster at the same draw and survives
     * more shots than a common one of plant fibre; a stack with no recipe at all falls back to the
     * registered item's own baseline (phase 1's wood alone).
     */
    static void aBowIsStrungAndWorkedItsOwnWayOnAStackWithAllItComesTo(GameTestHelper helper) {
        var archer = player(helper, "arms-fletching-2");
        archer.getInventory().setItem(1, new ItemStack(Items.ARROW, 64));
        var plain = com.devscafe.citymustgrow.common.arms.BowItems.get("yew");
        var fine = com.devscafe.citymustgrow.common.arms.BowItems
                .stack(new com.devscafe.citymustgrow.core.bow.BowArming("yew", "silk", "masterwork")).orElseThrow();
        helper.assertTrue(fine.get(com.devscafe.citymustgrow.common.weapon.BowComponent.get())
                .equals(new com.devscafe.citymustgrow.core.bow.BowArming("yew", "silk", "masterwork")),
                "the stack should carry its own recipe: " + fine.get(com.devscafe.citymustgrow.common.weapon.BowComponent.get()));
        helper.assertTrue(fine.getMaxDamage() > new ItemStack(plain).getMaxDamage(),
                "a masterwork bow in silk should outlast the plain wood alone: " + fine.getMaxDamage()
                        + " vs " + new ItemStack(plain).getMaxDamage());
        float plainSpeed = shoot(helper, archer, plain, 30);
        float fineSpeed = shootStack(helper, archer, fine, 30);
        helper.assertTrue(fineSpeed > plainSpeed,
                "strung and worked, the same wood should fly faster at the same draw: " + fineSpeed + " vs " + plainSpeed);
        helper.assertTrue(com.devscafe.citymustgrow.common.arms.BowItems
                .stack(new com.devscafe.citymustgrow.core.bow.BowArming("driftwood", "silk", "common")).isEmpty(),
                "no wood the fletcher does not know should ever come to a stack");
        leave(helper, archer);
        helper.succeed();
    }

    /** Draws {@code bow} for {@code ticks} and releases it, returning the loosed arrow's speed. */
    private static float shoot(GameTestHelper helper, ServerPlayer archer, net.minecraft.world.item.Item bow, int ticks) {
        return shootStack(helper, archer, new ItemStack(bow), ticks);
    }

    /** As {@link #shoot}, but of a stack already dressed with its own recipe. */
    private static float shootStack(GameTestHelper helper, ServerPlayer archer, ItemStack stack, int ticks) {
        var level = helper.getLevel();
        archer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var own = (com.devscafe.citymustgrow.common.arms.OwnBowItem) stack.getItem();
        int left = own.getUseDuration(stack, archer) - ticks;
        var before = new java.util.ArrayList<>(level.getEntitiesOfClass(Arrow.class, archer.getBoundingBox().inflate(16)));
        own.releaseUsing(stack, level, archer, left);
        var after = new java.util.ArrayList<>(level.getEntitiesOfClass(Arrow.class, archer.getBoundingBox().inflate(16)));
        after.removeAll(before);
        helper.assertTrue(!after.isEmpty(), "the bow should have loosed an arrow");
        var fresh = after.get(0);
        float speed = (float) fresh.getDeltaMovement().length();
        fresh.discard();
        return speed;
    }
}
