package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.common.defense.DefenseSavedData;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Troop trees in the world (decision arvores-de-tropas): a village enlists its culture's troops, its
 * soldiers rise by experience when it pays their kit, and the branch the player chose wins.
 */
final class TroopGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final ResourceId LEATHER = ResourceId.parse("leather");
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId BOW_OF_ASH = ResourceId.parse("citymustgrow:bow_of_ash");

    private TroopGameTests() {
    }

    static ResourceId troop(String culture, String name) {
        return ResourceId.parse("citymustgrow:troop/" + culture + "/" + name);
    }

    /**
     * A recruit with the experience its troop asks for becomes a militiaman on the village's next
     * upgrade, but only once the village can pay the militia's kit from its stock: the same body,
     * the same inhabitant, the census office following, the experience spent.
     */
    static void aRecruitWithEnoughExperienceIsUpgradedWhenTheVillagePays(GameTestHelper helper) {
        var village = found(helper, "Recruta Teste", Landscape.PLAINS);
        var soldier = enlist(helper, village, troop("plains", "recruit"));
        var defense = defense(helper);
        defense.troops().earn(soldier.getUUID(), 40);

        helper.assertTrue(defense.upgrade(village).isEmpty(), "no leather in stock: nobody rises");
        helper.assertTrue(soldier.persona().equals(Optional.of(troop("plains", "recruit"))), "still a recruit");

        village.stockpile().deposit(LEATHER, 2);
        var made = defense.upgrade(village);
        helper.assertTrue(made.size() == 1 && made.getFirst().to().id().equals(troop("plains", "militia")),
                "the recruit becomes a militiaman: " + made);
        helper.assertTrue(soldier.persona().equals(Optional.of(troop("plains", "militia"))) && soldier.isAlive()
                && soldier.combatant(), "the same body is the militiaman now: " + soldier.persona());
        helper.assertTrue(soldier.outfit().equals("troop/plains/militia"), "and wears the militia's skin: " + soldier.outfit());
        helper.assertTrue(soldier.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.LEATHER_CHESTPLATE),
                "with the militia's kit");
        helper.assertTrue(village.stockpile().amount(LEATHER) == 0, "the village paid the kit");
        helper.assertTrue(defense.troops().xp(soldier.getUUID()) == 0, "the experience was spent");
        helper.assertTrue(village.census().byBody(soldier.getUUID()).flatMap(person -> person.office())
                .equals(Optional.of(troop("plains", "militia"))), "the census office follows the troop");
        cleanUp(helper, village);
        helper.succeed();
    }

    /**
     * A desert village is of the desert's culture: its recruits are the dune folk's, with their
     * spears and their skin, and its founding garrison is the dune folk's spearmen and crossbowmen.
     */
    static void aDesertVillagesRecruitWearsTheDesertCulturesTroop(GameTestHelper helper) {
        var village = found(helper, "Duna Teste", Landscape.DESERT);
        var defense = defense(helper);
        helper.assertTrue(defense.nextTroop(village, 0, true).map(Persona::id).equals(Optional.of(troop("desert", "spearman")))
                        && defense.nextTroop(village, 1, true).map(Persona::id).equals(Optional.of(troop("desert", "crossbowman"))),
                "the founding garrison is of the desert: " + defense.nextTroop(village, 0, true).map(Persona::id));
        var recruit = defense.nextTroop(village, 5, false).orElseThrow();
        helper.assertTrue(recruit.id().equals(troop("desert", "recruit")), "a desert village enlists desert recruits: " + recruit.id());
        var soldier = enlist(helper, village, recruit.id());
        helper.assertTrue(soldier.outfit().equals("troop/desert/recruit"), "in the desert recruit's skin: " + soldier.outfit());
        helper.assertTrue(com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(soldier.getMainHandItem())
                        .filter(weapon -> weapon.family().equals("spear") && weapon.material().equals("poor_iron")).isPresent(),
                "with the dune folk's spear, a rusty one of poor iron: " + soldier.getMainHandItem());
        var plains = found(helper, "Planura Teste", Landscape.FOREST);
        helper.assertTrue(defense.nextTroop(plains, 5, false).map(Persona::id).equals(Optional.of(troop("plains", "recruit"))),
                "a forest village is of the plains' culture");
        villages(helper).remove(plains.id());
        cleanUp(helper, village);
        helper.succeed();
    }

    /**
     * The player chose the archer's branch for a militiaman: with the experience and a stock that
     * would pay any branch, the village makes him a hunter, not the footman it would choose itself;
     * the garrison panel shows his tier, his experience and his branches.
     */
    static void thePlayersBranchChoiceIsHonoured(GameTestHelper helper) {
        var village = found(helper, "Escolha Teste", Landscape.PLAINS);
        var soldier = enlist(helper, village, troop("plains", "militia"));
        var defense = defense(helper);
        defense.troops().earn(soldier.getUUID(), 90);
        var panel = defense.garrison(helper.absolutePos(CENTER)).orElseThrow();
        var row = panel.guards().stream().filter(guard -> guard.entity() == soldier.getId()).findFirst().orElseThrow();
        helper.assertTrue(row.tier() == 2 && row.xp() == 90 && row.next() == 80 && row.ready()
                        && row.branches().contains(troop("plains", "hunter").toString()) && row.branches().size() == 5
                        && row.chosen().isEmpty(),
                "the panel shows the militiaman's tier, experience and branches: " + row);
        defense.troops().choose(soldier.getUUID(), Optional.of(troop("plains", "hunter")));
        village.stockpile().deposit(IRON, 10);
        village.stockpile().deposit(LEATHER, 10);
        village.stockpile().deposit(BOW_OF_ASH, 1);

        var made = defense.upgrade(village);
        helper.assertTrue(made.size() == 1 && made.getFirst().to().id().equals(troop("plains", "hunter")),
                "the player's branch wins over what the garrison lacks: " + made);
        helper.assertTrue(soldier.getMainHandItem().getItem() instanceof net.minecraft.world.item.BowItem
                        && soldier.holdsRangedWeapon(), "the hunter shoots");
        helper.assertTrue(village.stockpile().amount(BOW_OF_ASH) == 0 && village.stockpile().amount(IRON) == 10,
                "the hunter's kit was paid, not the footman's");
        helper.assertTrue(defense.troops().choice(soldier.getUUID()).isEmpty() && defense.troops().xp(soldier.getUUID()) == 10,
                "the choice is spent and the experience left over kept");
        cleanUp(helper, village);
        helper.succeed();
    }

    private static com.devscafe.citymustgrow.core.weapon.WeaponRecipe made(String family, String material, String quality) {
        var recipe = new com.devscafe.citymustgrow.core.weapon.Arming(family, material, quality)
                .recipe(com.devscafe.citymustgrow.common.weapon.Armouries.current(), 7).orElseThrow();
        return recipe.madeBy("Mestre Teste");
    }

    /**
     * A militiaman is made a spearman (decision forja-e-armas §7). With a wrought iron spear in the
     * village's armoury the kit is paid without the weapon's iron, the spear leaves the armoury, once,
     * and the soldier holds that very spear; a weapon of another kind is left where it lies.
     */
    static void anUpgradeTakesItsWeaponFromTheVillagesArmoury(GameTestHelper helper) {
        var village = found(helper, "Arsenal Teste", Landscape.PLAINS);
        var soldier = enlist(helper, village, troop("plains", "militia"));
        var defense = defense(helper);
        var armoury = com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(helper.getLevel());
        var spear = made("spear", "wrought_iron", "tempered");
        var messer = made("messer", "poor_iron", "common");
        armoury.deliver(village.id(), messer);
        armoury.deliver(village.id(), spear);
        var asked = defense.wanted(village);
        helper.assertTrue(!asked.isEmpty() && asked.getLast().family().equals("messer"),
                "the garrison asks its smith for its soldiers' next weapons, then a reserve of their own: " + asked);
        defense.troops().earn(soldier.getUUID(), 90);
        defense.troops().choose(soldier.getUUID(), Optional.of(troop("plains", "spearman")));
        helper.assertTrue(defense.wanted(village).getFirst().equals(new com.devscafe.citymustgrow.core.weapon.Arming("spear", "wrought_iron", "common")),
                "the branch chosen for the soldier is what the smith is asked for first: " + defense.wanted(village));
        village.stockpile().deposit(IRON, 10);
        village.stockpile().deposit(LEATHER, 10);

        var upgrades = defense.upgrade(village);
        helper.assertTrue(upgrades.size() == 1 && upgrades.getFirst().to().id().equals(troop("plains", "spearman")) && upgrades.getFirst().armed(),
                "the militiaman should be made a spearman armed from the armoury: " + upgrades);
        var held = com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(soldier.getMainHandItem());
        helper.assertTrue(held.equals(Optional.of(spear)), "the soldier should hold the armoury's own spear, holds " + held);
        helper.assertTrue(armoury.weapons(village.id()).equals(List.of(messer)), "the spear should have left the armoury, once, and the messer stayed: "
                + armoury.weapons(village.id()));
        helper.assertTrue(village.stockpile().amount(IRON) == 10 && village.stockpile().amount(LEATHER) == 9,
                "the kit should be paid without the weapon's iron: iron " + village.stockpile().amount(IRON));
        helper.assertTrue(defense.upgrade(village).isEmpty() && armoury.weapons(village.id()).size() == 1, "nothing is taken twice");
        armoury.forget(village.id());
        cleanUp(helper, village);
        helper.succeed();
    }

    /**
     * A soldier armed from the armoury with a weapon a player made and left there: the player, in
     * the world, is told a soldier carries it (decision aprendizes); for the village's own smith's
     * work nobody is.
     */
    static void aSoldierArmedWithAPlayersSpearTellsItsMaker(GameTestHelper helper) {
        var village = found(helper, "Lança Alheia Teste", Landscape.PLAINS);
        var soldier = enlist(helper, village, troop("plains", "militia"));
        var other = enlist(helper, village, troop("plains", "militia"));
        var defense = defense(helper);
        var armoury = com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(helper.getLevel());
        var player = GameTestSupport.connectPlayer(helper, "Lanceira");
        try {
            var hers = made("spear", "wrought_iron", "balanced").madeBy("Lanceira");
            armoury.deliver(village.id(), hers);
            defense.troops().earn(soldier.getUUID(), 90);
            defense.troops().choose(soldier.getUUID(), Optional.of(troop("plains", "spearman")));
            village.stockpile().deposit(IRON, 10);
            village.stockpile().deposit(LEATHER, 10);
            int told = com.devscafe.citymustgrow.common.apprentice.Delivered.told();

            var upgrades = defense.upgrade(village);
            var held = com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(soldier.getMainHandItem());
            helper.assertTrue(upgrades.size() == 1 && held.equals(Optional.of(hers)), "the soldier should carry the player's spear: " + upgrades + ", holds " + held);
            helper.assertTrue(com.devscafe.citymustgrow.common.apprentice.Delivered.told() == told + 1,
                    "its maker should be told, once: " + (com.devscafe.citymustgrow.common.apprentice.Delivered.told() - told));

            // The village's own work arms the next soldier, and nobody is told.
            armoury.deliver(village.id(), made("spear", "wrought_iron", "common"));
            defense.troops().earn(other.getUUID(), 90);
            defense.troops().choose(other.getUUID(), Optional.of(troop("plains", "spearman")));
            helper.assertTrue(defense.upgrade(village).size() == 1 && com.devscafe.citymustgrow.common.apprentice.Delivered.told() == told + 1,
                    "a spear of the village's own make tells nobody");
            helper.assertFalse(com.devscafe.citymustgrow.common.apprentice.Delivered.carried(helper.getLevel(), hers.madeBy("Ninguém")),
                    "a maker who is not in the world is not told");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
            armoury.forget(village.id());
            cleanUp(helper, village);
        }
        helper.succeed();
    }

    /**
     * A village with no such weapon in its armoury (no smith, or one that made something else) is
     * not stuck: the kit is paid in iron, as ever, and the soldier is armed all the same, with a
     * weapon of ours of the kind its troop holds.
     */
    static void anUpgradeWithoutAWeaponInTheArmouryPaysIronAsEver(GameTestHelper helper) {
        var village = found(helper, "Sem Arsenal Teste", Landscape.PLAINS);
        var soldier = enlist(helper, village, troop("plains", "militia"));
        var defense = defense(helper);
        var armoury = com.devscafe.citymustgrow.common.smith.ArmourySavedData.of(helper.getLevel());
        var messer = made("messer", "poor_iron", "common");
        armoury.deliver(village.id(), messer);
        defense.troops().earn(soldier.getUUID(), 90);
        defense.troops().choose(soldier.getUUID(), Optional.of(troop("plains", "spearman")));
        village.stockpile().deposit(LEATHER, 10);
        helper.assertTrue(defense.upgrade(village).isEmpty(), "without iron and without the weapon the upgrade waits");
        village.stockpile().deposit(IRON, 10);

        var upgrades = defense.upgrade(village);
        helper.assertTrue(upgrades.size() == 1 && !upgrades.getFirst().armed(), "the militiaman should be made a spearman, paid in full: " + upgrades);
        helper.assertTrue(village.stockpile().amount(IRON) == 8 && village.stockpile().amount(LEATHER) == 9,
                "the kit should be paid with its iron: iron " + village.stockpile().amount(IRON));
        var held = com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(soldier.getMainHandItem());
        helper.assertTrue(held.filter(weapon -> weapon.family().equals("spear") && weapon.material().equals("wrought_iron")).isPresent(),
                "the soldier should be armed all the same, with a wrought iron spear: " + held);
        helper.assertTrue(armoury.weapons(village.id()).equals(List.of(messer)), "the armoury's messer is nothing a spearman takes");
        armoury.forget(village.id());
        cleanUp(helper, village);
        helper.succeed();
    }

    /**
     * A soldier of a troop armed with a weapon of ours (the dune folk's recruit: a rusty spear of
     * poor iron) holds the mod's weapon item with that recipe on it, hits through the weapon's own
     * damage hook (a thrust goes through part of a pig's armour: more is lost than vanilla's armour
     * would let through), and kills what it is set on.
     */
    static void aSoldierArmedWithAWeaponOfOursFightsWithIt(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = found(helper, "Lanca Teste", Landscape.DESERT);
        // Fed: a hungry village would draw the caravans of the tests around it.
        village.stockpile().deposit(ResourceId.parse("minecraft:bread"), 64);
        villages(helper).save(village);
        var soldier = enlist(helper, village, troop("desert", "recruit"));
        var stack = soldier.getMainHandItem();
        var recipe = com.devscafe.citymustgrow.common.weapon.WeaponItem.recipe(stack);
        helper.assertTrue(stack.is(com.devscafe.citymustgrow.common.weapon.WeaponItem.get()) && recipe.isPresent()
                        && recipe.get().family().equals("spear") && recipe.get().material().equals("poor_iron")
                        && recipe.get().quality().equals("rusty")
                        && com.devscafe.citymustgrow.common.weapon.Armouries.current().valid(recipe.get()),
                "the recruit should hold the mod's weapon, a rusty spear of poor iron: " + stack + " " + recipe);
        helper.assertTrue(com.devscafe.citymustgrow.common.weapon.WeaponItem.kind(stack)
                        .equals(Optional.of(com.devscafe.citymustgrow.core.weapon.DamageKind.PIERCE)), "a spear thrusts");
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, CENTER.offset(1, 0, -2));
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(20);
        pig.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(40);
        pig.setHealth(40);
        helper.runAfterDelay(5, () -> {
            float damage = (float) soldier.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            helper.assertTrue(damage > 3, "the spear's damage should be on the soldier's hit, it is " + damage);
            // Vanilla's armour, twenty points and no toughness, on the plain hit and on the hit with the thrust's bonus.
            float bonus = com.devscafe.citymustgrow.common.weapon.WeaponItem.hit(stack, pig, damage);
            float plain = damage * (1 - Math.clamp(20 - damage / 2, 20 * 0.2f, 20f) / 25);
            float pierced = (damage + bonus) * (1 - Math.clamp(20 - (damage + bonus) / 2, 20 * 0.2f, 20f) / 25);
            float before = pig.getHealth();
            soldier.doHurtTarget(level, pig);
            float lost = before - pig.getHealth();
            pig.discard();
            helper.assertTrue(bonus > 0 && lost > plain + 0.05f && Math.abs(lost - pierced) < 0.05f,
                    "the thrust should go through armour by the weapon's hook: lost " + lost + ", plain " + plain + ", pierced " + pierced);
            var husk = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.HUSK, CENTER.offset(2, 0, 2));
            // The bodies of the test village stand still; this one is let loose: its own melee goal does the rest.
            soldier.setNoAi(false);
            soldier.setTarget(husk);
            helper.succeedWhen(() -> {
                boolean dead = !husk.isAlive();
                if (dead) {
                    cleanUp(helper, village);
                }
                helper.assertTrue(dead, "the soldier should kill the husk with its spear, it has " + husk.getHealth() + " left");
            });
        });
    }

    private static Village found(GameTestHelper helper, String name, Landscape landscape) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), landscape), name, level.getSeed(),
                level.getGameTime());
        // Garrisoned already: the runtime raises nobody of its own meanwhile.
        level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).markGarrisoned(village.id(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }

    /** One of the village's people, in the world, takes up the office of {@code troop} and is on its roster. */
    private static Actor enlist(GameTestHelper helper, Village village, ResourceId troop) {
        var level = helper.getLevel();
        village.growPopulation(2);
        var census = village.census();
        var bodies = new ArrayList<Actor>();
        for (var person : census.unbound()) {
            var body = GameTestSupport.townsfolk(helper, CENTER.offset(bodies.size(), 0, 1));
            body.setNoAi(true);
            census.bind(person.id(), body.getUUID());
            bodies.add(body);
        }
        var persona = CityMustGrow.running().orElseThrow().personas().get(troop).orElseThrow();
        var recruit = Offices.recruits(level, village).getFirst();
        var soldier = Offices.enlist(level, village, recruit, persona);
        soldier.serve(village.id(), village.name(), persona);
        level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE).hire(village.id(), soldier.getUUID(), level.getGameTime());
        villages(helper).save(village);
        return soldier;
    }

    private static LevelDefense defense(GameTestHelper helper) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(helper.getLevel().dimension())
                .orElseThrow().defense();
    }

    private static void cleanUp(GameTestHelper helper, Village village) {
        var level = helper.getLevel();
        List<UUID> bodies = village.census().livingPeople().stream().flatMap(person -> person.body().stream()).toList();
        bodies.forEach(id -> Optional.ofNullable(level.getEntity(id)).ifPresent(net.minecraft.world.entity.Entity::discard));
        var rosters = level.getDataStorage().computeIfAbsent(DefenseSavedData.TYPE);
        List.copyOf(rosters.hired(village.id())).forEach(guard -> rosters.dismiss(village.id(), guard));
        villages(helper).remove(village.id());
    }
}
