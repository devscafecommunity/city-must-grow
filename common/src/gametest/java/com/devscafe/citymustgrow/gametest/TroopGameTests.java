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
    private static final ResourceId BOW = ResourceId.parse("bow");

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
        village.stockpile().deposit(BOW, 1);

        var made = defense.upgrade(village);
        helper.assertTrue(made.size() == 1 && made.getFirst().to().id().equals(troop("plains", "hunter")),
                "the player's branch wins over what the garrison lacks: " + made);
        helper.assertTrue(soldier.getMainHandItem().is(Items.BOW) && soldier.holdsRangedWeapon(), "the hunter shoots");
        helper.assertTrue(village.stockpile().amount(BOW) == 0 && village.stockpile().amount(IRON) == 10,
                "the hunter's kit was paid, not the footman's");
        helper.assertTrue(defense.troops().choice(soldier.getUUID()).isEmpty() && defense.troops().xp(soldier.getUUID()) == 10,
                "the choice is spent and the experience left over kept");
        cleanUp(helper, village);
        helper.succeed();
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
