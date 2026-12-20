package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.Foes;
import com.devscafe.citymustgrow.common.bandit.Band;
import com.devscafe.citymustgrow.common.bandit.BanditSavedData;
import com.devscafe.citymustgrow.common.bandit.Bandits;
import com.devscafe.citymustgrow.common.bandit.Hideouts;
import com.devscafe.citymustgrow.common.bandit.PlayerValuables;
import com.devscafe.citymustgrow.common.defense.ThreatFilter;
import com.devscafe.citymustgrow.common.reading.Books;
import com.devscafe.citymustgrow.common.reading.Readings;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.bandit.EncounterOdds;
import com.devscafe.citymustgrow.core.bandit.Ledger;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Bandits in the world (decision bandidos-e-desvantagem): a lone player is called on for their
 * purse and then attacked; a strong party sees the band flee and vanish once out of sight; the odds
 * spare a new player and keep a cooldown; a hideout raised on its site is kept by its chief, shows
 * on the map and is cleared when he falls; raiders sent at a village are its threats and its guards
 * fight them.
 */
final class BanditGameTests {

    private static final long DAY = 24_000;

    private BanditGameTests() {
    }

    private static Bandits bandits() {
        return CityMustGrow.running().orElseThrow().bandits();
    }

    private static ServerPlayer player(GameTestHelper helper, String name, BlockPos at) {
        var player = GameTestSupport.connectPlayer(helper, name);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        // Bandits strike for real: the player must outlive the test.
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 2_400, 4));
        return player;
    }

    private static void leave(GameTestHelper helper, ServerPlayer player) {
        var mod = CityMustGrow.running().orElseThrow();
        Taverns.data(helper.getLevel()).put(player.getUUID(), Retinue.NONE);
        mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
        mod.bandits().bandOf(player.getUUID()).ifPresent(band -> band.members().forEach(Actor::discard));
        helper.getLevel().getServer().getPlayerList().remove(player);
    }

    private static void arm(ServerPlayer player) {
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
    }

    /**
     * A bare player alone: the band met behind them, far the stronger, calls for the purse, then
     * strikes: every one of them goes for the player. The bandits are outlaws: the village's guards'
     * foes and threats.
     */
    static void aLonePlayerIsCalledOnForTheirPurseThenAttacked(GameTestHelper helper) {
        var player = player(helper, "bandit-prey", helper.absolutePos(new BlockPos(4, 1, 4)));
        var band = bandits().encounter(player, helper.absolutePos(new BlockPos(16, 1, 16)))
                .orElseThrow(() -> helper.assertionException(Component.literal("no band was met")));
        helper.assertTrue(band.purpose() == Band.Purpose.ROAD && band.members().size() >= 2 && band.members().size() <= 4,
                "a band of two to four after a lone player: " + band.members().size());
        helper.assertTrue(band.members().stream().allMatch(member -> Bandits.bandit(member) && Foes.outlaw(member)
                        && member.persona().map(id -> id.path().startsWith("bandit/")).orElse(false)),
                "bandits all, outlaws all, of the bandits' troops");
        helper.assertTrue(band.members().stream().allMatch(ThreatFilter::counts), "a village counts them as threats");
        helper.assertTrue(Bandits.data(helper.getLevel()).ledger(player.getUUID()).today() == 1, "the encounter is in the ledger");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(band.phase() == Band.Phase.DEMANDED,
                        "far the stronger, they call for the purse first: " + band.phase()))
                .thenWaitUntil(() -> helper.assertTrue(band.phase() == Band.Phase.FIGHTING
                                && band.members().stream().allMatch(member -> member.getTarget() == player),
                        "then all of them go for the player: " + band.phase()))
                .thenExecute(() -> {
                    leave(helper, player);
                    band.members().forEach(Actor::discard);
                })
                .thenSucceed();
    }

    /**
     * A player in iron with six footmen: the band, far the weaker, flees as soon as it sees them,
     * and once out of everyone's sight it is gone from the world.
     */
    static void aStrongPartySeesTheBanditsFleeAndVanish(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var player = player(helper, "bandit-scarer", helper.absolutePos(new BlockPos(4, 1, 4)));
        arm(player);
        var footman = com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:troop/plains/footman");
        Taverns.data(level).put(player.getUUID(), Retinue.NONE.hire(footman, 6, 1, Taverns.today(level)));
        mod.taverns().follow(player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(mod.taverns().bodies().of(player.getUUID()).size() == 6
                        && mod.taverns().bodies().of(player.getUUID()).stream().allMatch(body -> body.tickCount > 5),
                        "six footmen follow the player"))
                .thenExecute(() -> {
                    var band = mod.bandits().encounter(player, helper.absolutePos(new BlockPos(18, 1, 18)))
                            .orElseThrow(() -> helper.assertionException(Component.literal("no band was met")));
                    helper.assertTrue(band.members().size() >= 5, "a bigger band against a bigger party: " + band.members().size());
                })
                .thenWaitUntil(() -> helper.assertTrue(mod.bandits().bandOf(player.getUUID()).map(Band::phase)
                        .filter(Band.Phase.FLEEING::equals).isPresent(), "far the weaker, they flee"))
                .thenExecute(() -> {
                    // The player and their company go far off: nobody sees the bandits any more.
                    var away = player.blockPosition().offset(300, 0, 0);
                    mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
                    Taverns.data(level).put(player.getUUID(), Retinue.NONE);
                    player.snapTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
                })
                .thenWaitUntil(() -> helper.assertTrue(mod.bandits().bandOf(player.getUUID()).isEmpty()
                                && level.getEntitiesOfClass(Actor.class, new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(48),
                                Bandits::bandit).isEmpty(),
                        "out of sight, the fled band is gone from the world"))
                .thenExecute(() -> leave(helper, player))
                .thenSucceed();
    }

    /**
     * The odds of a player far from every village: none for a newcomer; for a player of some days
     * the chance a check; none again just after an encounter, and none past the day's budget.
     */
    static void theOddsSpareANewPlayerAndKeepACooldown(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var player = player(helper, "bandit-odds", helper.absolutePos(new BlockPos(4, 1, 4)).offset(100_000, 0, 100_000));
        player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), 0);
        var odds = mod.bandits().odds(player);
        helper.assertTrue(odds.spared().filter(EncounterOdds.Spared.NEW_PLAYER::equals).isPresent(), "a newcomer is spared: " + odds);
        helper.assertTrue(mod.bandits().check(player).isEmpty(), "and meets nobody");
        player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), (int) (3 * DAY));
        var seasoned = mod.bandits().odds(player);
        helper.assertTrue(seasoned.spared().isEmpty() && seasoned.chance() > 0.04, "a player of three days, alone: " + seasoned);
        Bandits.data(level).put(player.getUUID(), Ledger.NONE.met(level.getGameTime() - 100, level.getServer().overworld().getDayTime() / DAY));
        helper.assertTrue(mod.bandits().odds(player).spared().filter(EncounterOdds.Spared.COOLDOWN::equals).isPresent(),
                "not again so soon: " + mod.bandits().odds(player));
        long today = level.getServer().overworld().getDayTime() / DAY;
        Bandits.data(level).put(player.getUUID(), new Ledger(level.getGameTime() - 20_000, today, 2));
        helper.assertTrue(mod.bandits().odds(player).spared().filter(EncounterOdds.Spared.BUDGET::equals).isPresent(),
                "not more than the day's budget: " + mod.bandits().odds(player));
        Bandits.data(level).put(player.getUUID(), Ledger.NONE);
        leave(helper, player);
        helper.succeed();
    }

    /**
     * A hideout raised: a shack of logs and planks with its loot and its fire, on the map; a player
     * near it brings out its chief and two more, who fight the player; the chief killed, the hideout
     * is cleared and leaves the map.
     */
    static void aHideoutIsKeptByItsChiefAndClearedWhenHeFalls(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var ground = helper.absolutePos(new BlockPos(12, 0, 8));
        long key = ground.asLong() ^ 0x7465_7374L;
        var hut = mod.bandits().hideouts().raise(level, ground, key);
        var origin = hut.pos();
        helper.assertTrue(level.getBlockState(origin.offset(0, 1, 0)).is(net.minecraft.tags.BlockTags.LOGS),
                "a log at the hut's corner: " + level.getBlockState(origin.offset(0, 1, 0)));
        helper.assertTrue(level.getBlockEntity(origin.offset(1, 1, 1)) instanceof ChestBlockEntity chest
                        && chest.getItem(0).is(Items.EMERALD), "its loot in its chest");
        helper.assertTrue(level.getBlockState(Hideouts.door(level, hut)).isAir(), "an open doorway");
        helper.assertTrue(mod.bandits().parties(level).stream().anyMatch(party -> party.kind().equals(Bandits.HUT_PARTY)
                        && party.x() == origin.getX() && party.z() == origin.getZ()),
                "the hideout is on the map: " + mod.bandits().parties(level));
        var player = player(helper, "hut-raider", helper.absolutePos(new BlockPos(12, 1, 20)));
        arm(player);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(keepers(mod.bandits(), key).isPresent(), "a player near brings out its keepers"))
                .thenExecute(() -> {
                    var keepers = keepers(mod.bandits(), key).orElseThrow();
                    helper.assertTrue(keepers.members().size() == 3 && keepers.chief().isPresent()
                                    && keepers.chief().get().persona().map(id -> id.path().equals("bandit/chief")).orElse(false),
                            "its chief and two more: " + keepers.members().size());
                    helper.assertTrue(keepers.chief().get().getAttributeValue(Attributes.MAX_HEALTH) == 36, "the chief is tough");
                })
                .thenWaitUntil(() -> helper.assertTrue(keepers(mod.bandits(), key).map(Band::phase).filter(Band.Phase.FIGHTING::equals)
                        .isPresent(), "the intruder at the door is fought"))
                .thenExecute(() -> {
                    helper.assertTrue(Bandits.data(level).hut(key).map(BanditSavedData.Hut::state)
                            .filter(BanditSavedData.HutState.STANDING::equals).isPresent(), "while its chief lives, the hideout stands");
                    var chief = keepers(mod.bandits(), key).orElseThrow().chief().orElseThrow();
                    chief.hurtServer(level, level.damageSources().playerAttack(player), 1_000);
                })
                .thenWaitUntil(() -> helper.assertTrue(Bandits.data(level).hut(key).map(BanditSavedData.Hut::state)
                        .filter(BanditSavedData.HutState.CLEARED::equals).isPresent(), "the chief fallen, the hideout is cleared"))
                .thenExecute(() -> {
                    helper.assertTrue(mod.bandits().parties(level).stream().noneMatch(party -> party.kind().equals(Bandits.HUT_PARTY)
                            && party.x() == origin.getX() && party.z() == origin.getZ()), "and gone from the map");
                    keepers(mod.bandits(), key).ifPresent(band -> band.members().forEach(Actor::discard));
                    leave(helper, player);
                    for (var pos : BlockPos.betweenClosed(origin.offset(-1, 0, -1), origin.offset(9, 9, 10))) {
                        level.setBlock(pos, pos.getY() == origin.getY() ? Blocks.SMOOTH_STONE.defaultBlockState()
                                : Blocks.AIR.defaultBlockState(), 2);
                    }
                })
                .thenSucceed();
    }

    private static java.util.Optional<Band> keepers(Bandits bandits, long hut) {
        return bandits.bands().stream().filter(band -> band.purpose() == Band.Purpose.HUT && band.hut() == hut).findFirst();
    }

    /**
     * At night a hideout's raiders come at a village: the village's people see a message, the raiders
     * go for its people, and a guard of the village takes them on (outlaws are every fighter's foes).
     */
    static void raidersFromAHideoutComeAtAVillageAndItsGuardFightsThem(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(12, 1, 12));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center),
                Landscape.PLAINS), "Assaltada", level.getSeed(), level.getGameTime());
        GameTestSupport.villages(helper).save(village);
        var hut = new BanditSavedData.Hut(center.asLong() ^ 0x7261_6964L, center.offset(120, 0, 0), "plains",
                BanditSavedData.HutState.CLEARED, level.getGameTime());
        var player = player(helper, "raid-witness", helper.absolutePos(new BlockPos(4, 1, 4)));
        var guard = helper.spawn(com.devscafe.citymustgrow.common.actor.ActorType.get(), new BlockPos(6, 1, 12));
        var footman = personas().get(com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:troop/plains/footman")).orElseThrow();
        guard.applyPersona(footman);
        var band = mod.bandits().hideouts().raid(level, hut, village, helper.absolutePos(new BlockPos(18, 1, 12)))
                .orElseThrow(() -> helper.assertionException(Component.literal("no raiders came")));
        helper.assertTrue(band.purpose() == Band.Purpose.RAID && band.village().filter(village.id()::equals).isPresent()
                        && band.members().size() >= 2, "a raiding party at the village: " + band.members().size());
        helper.assertTrue(Bandits.data(level).lastRaid(village.id().value().toString()).isPresent(), "the raid is kept");
        // Held still, the raiders strike nobody: the guard takes them on only as foes on sight, not for a blow.
        band.members().forEach(member -> member.setNoAi(true));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(guard.getTarget() != null && Bandits.bandit(guard.getTarget()),
                        "the village's guard takes on a raider: " + guard.getTarget()))
                .thenExecute(() -> {
                    band.members().forEach(Actor::discard);
                    guard.discard();
                    GameTestSupport.villages(helper).remove(village.id());
                    leave(helper, player);
                })
                .thenSucceed();
    }

    private static com.devscafe.citymustgrow.common.actor.Personas personas() {
        return CityMustGrow.running().orElseThrow().personas();
    }

    /**
     * A hideout's site is a fact of the world before anybody calls {@code raise()} by hand: a
     * player who merely walks to a real site (found the same way {@link Hideouts#step} looks for
     * them, nobody invoking the debug path) must see its hut rise under {@link Bandits#tick} alone,
     * the wiring the loader hooks every real server tick.
     */
    static void aHideoutRisesUnderAPlayerWhoWalksToItsRealSiteWithNoDebugCall(GameTestHelper helper) {
        var mod = CityMustGrow.running().orElseThrow();
        var level = helper.getLevel();
        long seed = level.getSeed();
        // Far out along +X: well clear of every other test's little structure, still a fact of this seed.
        com.devscafe.citymustgrow.core.bandit.HutSites.Site site = null;
        outer:
        for (int rx = 24; rx < 64; rx++) {
            for (int rz = -5; rz <= 5; rz++) {
                var found = com.devscafe.citymustgrow.core.bandit.HutSites.in(seed, rx, rz);
                if (found.isPresent()) {
                    site = found.get();
                    break outer;
                }
            }
        }
        helper.assertTrue(site != null, "this seed should give at least one site in such a wide search");
        var found = site;
        GameTestSupport.execute(helper, "forceload add " + (found.x() - 16) + " " + (found.z() - 16) + " "
                + (found.x() + 16) + " " + (found.z() + 16));
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, found.x(), found.z());
        var player = GameTestSupport.connectPlayer(helper, "hut-walker-natural");
        player.getStats().setValue(player, Stats.CUSTOM.get(Stats.PLAY_TIME), (int) (3 * DAY));
        player.snapTo(found.x() + 0.5, y, found.z() + 0.5, 0, 0);
        long key = found.key();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(Bandits.data(level).hut(key).map(BanditSavedData.Hut::state)
                                .filter(BanditSavedData.HutState.STANDING::equals).isPresent(),
                        "a real site, walked to with nobody calling raise() by hand, should rise a hideout"))
                .thenExecute(() -> {
                    var hut = Bandits.data(level).hut(key).orElseThrow();
                    keepers(mod.bandits(), key).ifPresent(band -> band.members().forEach(Actor::discard));
                    for (var pos : BlockPos.betweenClosed(hut.pos().offset(-1, 0, -1), hut.pos().offset(9, 9, 10))) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                    GameTestSupport.execute(helper, "forceload remove " + (found.x() - 16) + " " + (found.z() - 16) + " "
                            + (found.x() + 16) + " " + (found.z() + 16));
                    leave(helper, player);
                })
                .thenSucceed();
    }

    /** A book its carrier is in the middle of tempts bandits more than the same book closed (decision livros, §2.4 here). */
    static void aBookBeingReadTemptsTheBandits(GameTestHelper helper) {
        var player = GameTestSupport.connectPlayer(helper, "Erudita");
        player.setItemInHand(InteractionHand.MAIN_HAND, Readings.stack(Books.get("mircilium_the_great").orElseThrow()));
        var closed = PlayerValuables.of(player);
        helper.assertTrue(closed.reading() == 0, "a book carried but not begun is no book under way: " + closed);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        var open = PlayerValuables.of(player);
        helper.assertTrue(open.reading() == 1, "the book begun counts as the one being read: " + open);
        helper.assertTrue(open.temptation() > closed.temptation(), "and tempts the bandits more: " + closed.temptation() + " -> " + open.temptation());
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
