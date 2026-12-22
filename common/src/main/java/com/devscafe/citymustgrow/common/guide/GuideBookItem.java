package com.devscafe.citymustgrow.common.guide;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

/**
 * A guide book (decision livros-guia): a manual of a craft, opened at once on the client, teaching
 * nothing but what it says. One item for every book, which one in its {@code citymustgrow:guide}
 * component; the book itself (chapters, pages, pictures) is the client's, in its resources, so the
 * server only knows the ids of the books it hands out ({@link #SHIPPED}). Not a skill book
 * ({@code citymustgrow:skill_book}, decision livros): no reading time, no experience.
 */
public final class GuideBookItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "guide_book");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);
    public static final Identifier GUIDE_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "guide");
    public static final ResourceKey<DataComponentType<?>> GUIDE_KEY = ResourceKey.create(Registries.DATA_COMPONENT_TYPE, GUIDE_ID);

    /** The forge's manual. */
    public static final String MAN_AT_FORGE = "man_at_forge";
    /** The books the mod ships, each with the colour of its cover (the same its book file says; a test holds them together). */
    public static final Map<String, Integer> SHIPPED = shipped();

    private static Item item;
    private static DataComponentType<String> guide;
    /** What a use does on the client (opens the book); the client sets it, a server has none. */
    private static volatile Consumer<String> openOnClient = book -> {
    };

    private GuideBookItem(Properties properties) {
        super(properties);
    }

    private static Map<String, Integer> shipped() {
        var books = new LinkedHashMap<String, Integer>();
        books.put(MAN_AT_FORGE, 0x7A2E1E);
        return java.util.Collections.unmodifiableMap(books);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new GuideBookItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    /** A new component type, for the loader to register under {@link #GUIDE_KEY}. */
    public static DataComponentType<String> createGuide() {
        return DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    /** The registered component; loaders bind it once registered (whichever registry comes first). */
    public static void bindGuide(DataComponentType<String> registered) {
        guide = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the guide book item is not registered yet");
        }
        return item;
    }

    public static DataComponentType<String> guide() {
        if (guide == null) {
            throw new IllegalStateException("the guide component is not registered yet");
        }
        return guide;
    }

    /** The client tells what a use of a guide book does there. */
    public static void opensWith(Consumer<String> open) {
        openOnClient = open;
    }

    /** The book {@code book} as a stack: its id, and its cover's colour when it is one of ours. */
    public static ItemStack stack(String book) {
        var stack = new ItemStack(get());
        stack.set(guide(), book);
        var cover = SHIPPED.get(book);
        if (cover != null) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(cover)));
        }
        return stack;
    }

    /** One stack of each shipped book, for the creative tab. */
    public static List<ItemStack> shippedStacks() {
        var stacks = new ArrayList<ItemStack>();
        SHIPPED.keySet().forEach(book -> stacks.add(stack(book)));
        return stacks;
    }

    /** Which book a stack is; empty for a guide book with none (or anything else). */
    public static String book(ItemStack stack) {
        var book = guide == null ? null : stack.get(guide);
        return book == null ? "" : book;
    }

    /** The book's title, so that a book crafted, bought or given by command is named alike. */
    @Override
    public Component getName(ItemStack stack) {
        var book = book(stack);
        return book.isEmpty() ? super.getName(stack) : Component.translatable("citymustgrow.guide." + path(book) + ".title");
    }

    private static String path(String book) {
        int colon = book.indexOf(':');
        return colon < 0 ? book : book.substring(colon + 1);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var book = book(player.getItemInHand(hand));
        if (level.isClientSide() && !book.isEmpty()) {
            openOnClient.accept(book);
        }
        return InteractionResult.SUCCESS;
    }
}
