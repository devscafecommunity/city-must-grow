package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.garrisoned;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.map.KingdomMapFeed;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.quest.QuestPlan;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/**
 * Missions on the kingdom's map (decision missoes, «No mapa»): what a village offers is on the map
 * at its giver's; a mission taken is on the player's map with the people still to see, each where
 * their body stands (or at the village's center while out of sight), and once everyone needed was
 * heard, the giver to settle it with.
 */
final class MapQuestGameTests {

    private static final BlockPos AT = new BlockPos(8, 1, 5);
    private static final BlockPos BODY = new BlockPos(3, 1, 3);
    private static final int PEOPLE = 24;

    private MapQuestGameTests() {
    }

    static void theMapShowsWhereAMissionSendsThePlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(AT)), Landscape.PLAINS), "Vila do Mapa", level.getSeed(),
                level.getGameTime());
        for (int i = 0; i < PEOPLE; i++) {
            village.census().arrive(village.day());
        }
        villages(helper).save(village);
        garrisoned(helper, village);
        var player = connectPlayer(helper, "map-quester");
        var feed = new KingdomMapFeed(level, villages(helper), Optional::empty);
        var center = new KingdomMap.Point(village.site().center().x(), village.site().center().z());
        try {
            var offers = PeopleQuests.of(mod.quests().board(level, village));
            helper.assertTrue(!offers.isEmpty(), "a village of " + PEOPLE + " should offer a mission");
            var offer = offers.getFirst();
            var shared = feed.shared();
            var offeredPin = shared.quests().stream().filter(pin -> pin.origin().equals(offer.origin())).findFirst();
            helper.assertTrue(offeredPin.isPresent() && offeredPin.get().offered() && offeredPin.get().village().equals(village.name())
                            && offeredPin.get().giverAt().equals(center) && !offeredPin.get().giver().isEmpty(),
                    "what the village offers should be on the map at its giver's: " + offeredPin);

            var log = Quests.data(level).log();
            var source = Quests.SOURCES.stream().filter(each -> each.id().equals(offer.source())).findFirst().orElseThrow();
            QuestPlan plan = source.plan(offer, person -> "");
            var quest = log.accept(player.getUUID(), offer, Quests.today(level), plan.days());
            // The first person to see stands in the world; the others are out of sight.
            var first = plan.steps().stream().filter(QuestPlan.Step::required).findFirst().orElseThrow();
            var body = GameTestSupport.townsfolk(helper, BODY);
            body.setNoAi(true);
            village.census().bind(quest.roles().get(first.role()), body.getUUID());
            villages(helper).save(village);

            var mine = feed.forPlayer(feed.shared(), player);
            var pin = mine.quests().stream().filter(each -> each.id() == quest.id()).findFirst();
            helper.assertTrue(pin.isPresent(), "the mission taken should be on the player's map: " + mine.quests());
            var targets = pin.get().targets();
            long required = plan.steps().stream().filter(QuestPlan.Step::required).count();
            helper.assertTrue(targets.size() == plan.steps().size() && targets.stream().noneMatch(KingdomMap.Target::settle),
                    "everyone still to hear should be a place to go: " + targets);
            var seen = targets.getFirst();
            helper.assertTrue(seen.seen() && seen.at().x() == body.getBlockX() && seen.at().z() == body.getBlockZ(),
                    "someone in sight should be where their body stands: " + seen + " vs " + body.blockPosition());
            helper.assertTrue(targets.stream().skip(1).allMatch(target -> !target.seen() && target.at().equals(center)),
                    "someone out of sight should be at the village's center: " + targets);
            helper.assertTrue(mine.quests().stream().noneMatch(each -> each.offered() && each.origin().equals(offer.origin())),
                    "a mission taken is no longer on the map as offered");
            helper.assertTrue(pin.get().goal().equals(seen.at()), "a march to it should head for the first person to see");

            for (var step : plan.steps().stream().filter(QuestPlan.Step::required).toList()) {
                log.talk(player.getUUID(), quest.id(), quest.roles().get(step.role()), each -> source.plan(each.offer(), person -> ""));
            }
            var ripe = feed.forPlayer(feed.shared(), player).quests().stream().filter(each -> each.id() == quest.id()).findFirst()
                    .orElseThrow();
            helper.assertTrue(ripe.targets().getFirst().settle() && ripe.targets().getFirst().who().equals(ripe.giver())
                            && ripe.targets().size() == 1 + plan.steps().size() - required,
                    "once everyone needed was heard, the giver should be where to go first: " + ripe.targets());
            log.abandon(player.getUUID(), quest.id(), Quests.today(level));
            body.discard();
        } finally {
            level.getServer().getPlayerList().remove(player);
            villages(helper).remove(village.id());
        }
        helper.succeed();
    }
}
