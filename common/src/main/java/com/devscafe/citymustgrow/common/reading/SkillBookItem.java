package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * A skill book (decision livros): one item for every book, which one in its {@code citymustgrow:book}
 * component. Used, it is begun, taken up again, told how far, or closed when every page is read; while
 * it is carried by its reader it is read with the game's time (once a second, on the server); its bar
 * shows how far.
 */
public final class SkillBookItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "skill_book");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);
    private static final int BAR_WIDTH = 13;
    private static final int READING = 0x5DA9E9;
    private static final int READY = 0xE0B040;

    private static Item item;

    private SkillBookItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new SkillBookItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the skill book item is not registered yet");
        }
        return item;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer reader) {
            Readings.use(reader, player.getItemInHand(hand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot) {
        if (entity instanceof ServerPlayer reader && level.getGameTime() % Readings.STEP == 0) {
            Readings.tick(reader, stack, Readings.STEP);
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return stack.has(BookComponents.bookmark());
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        var mark = stack.get(BookComponents.bookmark());
        return mark == null ? 0 : (int) Math.round(BAR_WIDTH * mark.fraction());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        var mark = stack.get(BookComponents.bookmark());
        return mark != null && mark.ready() ? READY : READING;
    }
}
