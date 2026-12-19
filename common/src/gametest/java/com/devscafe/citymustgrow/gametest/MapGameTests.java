package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.connectPlayer;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.executeAt;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.townsfolk;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.map.KingdomMapFeed;
import com.devscafe.citymustgrow.common.map.KingdomMapItem;
import com.devscafe.citymustgrow.common.persistence.NetworkSavedData;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;

/**
 * The kingdom's map (decision mapa-do-reino): it is crafted, cartographers sell it, a player carries
 * it, and what it shows is what the server knows: the villages and the caravans on their way.
 */
final class MapGameTests {

    /** Far from the test grid and the other tests' villages. */
    private static final BlockPos FAR = new BlockPos(-300_000, 0, 9_000);
    private static final int APART = 200;
    private static final ResourceId BREAD = ResourceId.parse("bread");

    private MapGameTests() {
    }

    static void theKingdomsMapIsCraftedAndCarried(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var recipe = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, KingdomMapItem.ID));
        helper.assertTrue(recipe.isPresent(), "the kingdom's map should have a crafting recipe");
        var player = connectPlayer(helper, "Cartographa");
        try {
            helper.assertFalse(KingdomMapItem.carries(player), "an empty inventory carries no map");
            player.getInventory().add(new ItemStack(KingdomMapItem.get()));
            helper.assertTrue(KingdomMapItem.carries(player), "a map anywhere in the inventory is carried");
        } finally {
            server.getPlayerList().remove(player);
        }
        helper.succeed();
    }

    static void aCartographerSellsTheKingdomsMap(GameTestHelper helper) {
        var level = helper.getLevel();
        var cartographer = townsfolk(helper, new BlockPos(2, 1, 2));
        cartographer.setVillagerData(cartographer.getVillagerData()
                .withProfession(level.registryAccess(), VillagerProfession.CARTOGRAPHER).withLevel(2));
        boolean sells = cartographer.getOffers().stream().anyMatch(offer -> offer.getResult().is(KingdomMapItem.get()));
        helper.assertTrue(sells, "a journeyman cartographer should sell the kingdom's map: " + cartographer.getOffers().stream()
                .map(offer -> offer.getResult().getItem().toString()).toList());
        var farmer = townsfolk(helper, new BlockPos(4, 1, 2));
        farmer.setVillagerData(farmer.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.FARMER).withLevel(2));
        helper.assertFalse(farmer.getOffers().stream().anyMatch(offer -> offer.getResult().is(KingdomMapItem.get())),
                "only cartographers sell it");
        helper.succeed();
    }

    static void theKingdomsMapShowsTheVillagesAndTheirCaravans(GameTestHelper helper) {
        var tag = UUID.randomUUID().toString().substring(0, 8);
        var granaryPos = helper.absolutePos(BlockPos.ZERO).offset(FAR);
        var hamletPos = granaryPos.offset(APART, 0, 0);
        executeAt(helper, granaryPos, "citymustgrow debug found Mapa " + tag);
        executeAt(helper, hamletPos, "citymustgrow debug found Aldeola " + tag);
        executeAt(helper, granaryPos, "citymustgrow debug give minecraft:bread 200");
        var granary = village(helper, "Mapa " + tag);
        var hamlet = village(helper, "Aldeola " + tag);
        hamlet.stockpile().tryWithdraw(BREAD, hamlet.stockpile().amount(BREAD));
        granary.stockpile().tryWithdraw(BREAD, granary.stockpile().amount(BREAD) - 200);
        var network = helper.getLevel().getServer().overworld().getDataStorage().computeIfAbsent(NetworkSavedData.TYPE).network();
        helper.assertTrue(executeAt(helper, granaryPos, "citymustgrow debug network trade") == 1, "a caravan should leave");

        var map = new KingdomMapFeed(helper.getLevel(), villages(helper), () -> Optional.of(network)).shared();
        var granaryPlace = map.places().stream().filter(place -> place.name().equals(granary.name())).findFirst();
        helper.assertTrue(granaryPlace.isPresent() && map.places().stream().anyMatch(place -> place.name().equals(hamlet.name())),
                "both villages should be on the map: " + map.places());
        var center = granary.site().center();
        helper.assertTrue(granaryPlace.get().x() == center.x() && granaryPlace.get().z() == center.z()
                        && granaryPlace.get().radius() >= 24,
                "a village should be where its center is, with its land about it: " + granaryPlace.get());
        var route = map.trade().stream().filter(trade -> trade.from().equals(granary.name()) && trade.to().equals(hamlet.name()))
                .findFirst();
        helper.assertTrue(route.isPresent(), "the caravan's route should be on the map: " + map.trade());
        var way = route.get().way().points();
        helper.assertTrue(way.size() >= 2 && route.get().progress() >= 0 && route.get().progress() <= 1,
                "the route should run from one village to the other: " + route.get());
        var start = way.getFirst();
        helper.assertTrue(Math.hypot(start.x() - center.x(), start.z() - center.z())
                        < Math.hypot(way.getLast().x() - center.x(), way.getLast().z() - center.z()),
                "the route should start at the village the caravan left: " + way);
        executeAt(helper, hamletPos, "citymustgrow debug network arrive");
        helper.succeed();
    }

    private static Village village(GameTestHelper helper, String name) {
        return villages(helper).all().stream().filter(village -> village.name().equals(name)).findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("no village " + name)));
    }
}
