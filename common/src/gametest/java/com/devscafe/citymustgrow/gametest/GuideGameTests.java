package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.townsfolk;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.trade;

import com.devscafe.citymustgrow.common.guide.GuideBookItem;
import com.devscafe.citymustgrow.common.guide.Guides;
import com.devscafe.citymustgrow.common.item.CreativeTabs;
import com.devscafe.citymustgrow.common.smith.SmithWares;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Guide books on the server (decision livros-guia): the stack and its book, the recipe, the smith's offer, the tab. */
final class GuideGameTests {

    private GuideGameTests() {
    }

    private static boolean manAtForge(ItemStack stack) {
        var colours = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return stack.is(GuideBookItem.get()) && GuideBookItem.book(stack).equals(Guides.MAN_AT_FORGE)
                && colours != null && colours.colors().equals(List.of(Guides.SHIPPED.get(Guides.MAN_AT_FORGE)));
    }

    /**
     * A guide book carries its book through a save and a packet, is named after it, is written from
     * a book and an iron ingot, is sold by a weaponsmith of the first level for an emerald (and by
     * no other level or trade), and has its place on the mod's own pages.
     */
    // NeoForge deprecates the plain buffer for one that names the connection; the plain one is what both loaders have.
    @SuppressWarnings("deprecation")
    static void aGuideBookKeepsItsBookIsWrittenAtATableAndSoldByTheSmith(GameTestHelper helper) {
        var level = helper.getLevel();
        var stack = GuideBookItem.stack(Guides.MAN_AT_FORGE);
        helper.assertTrue(manAtForge(stack), "a guide book should carry its book and its cover: " + stack.getComponents());
        helper.assertTrue(stack.getHoverName().getContents() instanceof TranslatableContents name
                && name.getKey().equals("citymustgrow.guide.man_at_forge.title"), "it should be named after its book: " + stack.getHoverName());
        helper.assertTrue(stack.getMaxStackSize() == 1 && GuideBookItem.book(new ItemStack(Items.BOOK)).isEmpty()
                && GuideBookItem.book(new ItemStack(GuideBookItem.get())).isEmpty(), "one to a slot, and no book where none is written");

        var registries = level.registryAccess();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        var loaded = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).getOrThrow();
        helper.assertTrue(manAtForge(loaded), "a saved guide book should load with its book: " + loaded.getComponents());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        ItemStack.STREAM_CODEC.encode(buffer, stack);
        helper.assertTrue(manAtForge(ItemStack.STREAM_CODEC.decode(buffer)), "a guide book sent to a client should arrive with its book");

        var input = CraftingInput.of(2, 1, List.of(new ItemStack(Items.BOOK), new ItemStack(Items.IRON_INGOT)));
        var recipe = level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        var written = recipe.map(found -> found.value().assemble(input, registries)).orElse(ItemStack.EMPTY);
        helper.assertTrue(manAtForge(written), "a book and an iron ingot should make Man at Forge: " + written);
        helper.assertTrue(recipe.get().id().identifier().getPath().equals("guide_book_man_at_forge"),
                "by the guide's own recipe and no other: " + recipe.get().id());

        var smith = townsfolk(helper, new BlockPos(0, 1, 0));
        smith.setNoAi(true);
        trade(smith, VillagerProfession.WEAPONSMITH, 1);
        var sold = smith.getOffers().stream().filter(offer -> manAtForge(offer.getResult())).toList();
        boolean cheap = sold.size() == 1 && sold.getFirst().getBaseCostA().is(Items.EMERALD)
                && sold.getFirst().getBaseCostA().getCount() == SmithWares.GUIDE_PRICE && SmithWares.GUIDE_PRICE == 1;
        int offers = smith.getOffers().size();
        smith.discard();
        helper.assertTrue(cheap, "a weaponsmith of the first level should sell the forge's manual for an emerald, among " + offers + " offers");
        for (int higher = 2; higher <= 5; higher++) {
            helper.assertTrue(SmithWares.offersFor(VillagerProfession.WEAPONSMITH, higher, 1L, "x").stream()
                    .noneMatch(offer -> offer.getResult().is(GuideBookItem.get())), "once is enough: not again at level " + higher);
        }
        helper.assertTrue(SmithWares.offersFor(VillagerProfession.LIBRARIAN, 1, 1L, "x").isEmpty(), "and no other trade sells it");

        helper.assertTrue(CreativeTabs.GOODS.contents().stream().filter(GuideGameTests::manAtForge).count() == 1,
                "each shipped guide book should be on the goods page once");
        helper.succeed();
    }
}
