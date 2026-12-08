package com.devscafe.citymustgrow.client.storehouse;

import com.devscafe.citymustgrow.client.village.VillageBookScreen;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;
import com.devscafe.citymustgrow.protocol.VillageChestSearch;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The village chest's screen, drawn on vanilla's large chest: a page of the village's stock, one
 * good a slot, with how much the village really holds written small over each slot (a slot shows a
 * stack at most), a search box by the title and the page turned with the buttons or the wheel.
 * Everything comes from the menu: the screen decides nothing.
 */
public final class VillageChestScreen extends AbstractContainerScreen<VillageChestMenu> {

    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final int TOP = VillageChestMenu.ROWS * 18 + 17;
    private static final int TEXT = 0xFF404040;
    private static final int PLENTY = 0xFFFFFFFF;
    private static final int NEARLY_FULL = 0xFFFFE04D;
    private static final int FULL = 0xFFFF6B5E;
    /** A good is nearly full from this share of the capacity on (the server's own threshold). */
    private static final int NEARLY_FULL_PERCENT = 90;
    private static final int SEARCH_X = 88;
    private static final int SEARCH_Y = 4;
    private static final int SEARCH_WIDTH = 80;
    private static final int SEARCH_HEIGHT = 12;
    private static final int TITLE_WIDTH = SEARCH_X - 12;
    private static final int PAGE_Y = 126;
    private static final int PAGE_BUTTON = 12;
    private static final int PREVIOUS_X = 116;
    private static final int NEXT_X = 156;
    private static final int ESCAPE = 256;

    private EditBox search;
    private Button previous;
    private Button next;

    public VillageChestScreen(VillageChestMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = 114 + VillageChestMenu.ROWS * 18;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        var typed = search == null ? "" : search.getValue();
        search = addRenderableWidget(new EditBox(font, leftPos + SEARCH_X, topPos + SEARCH_Y, SEARCH_WIDTH, SEARCH_HEIGHT,
                Component.translatable("citymustgrow.market.search")));
        search.setMaxLength(VillageChestSearch.MAX_TEXT);
        search.setHint(Component.translatable("citymustgrow.market.search"));
        search.setValue(typed);
        search.setResponder(this::search);
        previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> turn(VillageChestMenu.PREVIOUS_PAGE))
                .bounds(leftPos + PREVIOUS_X, topPos + PAGE_Y, PAGE_BUTTON, PAGE_BUTTON).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), button -> turn(VillageChestMenu.NEXT_PAGE))
                .bounds(leftPos + NEXT_X, topPos + PAGE_Y, PAGE_BUTTON, PAGE_BUTTON).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        previous.active = menu.page() > 0;
        next.active = menu.page() < menu.pages() - 1;
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(PREVIOUS_X + PAGE_BUTTON, PAGE_Y, NEXT_X - PREVIOUS_X - PAGE_BUTTON, PAGE_BUTTON, mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(font, menu.capacity() > 0
                    ? Component.translatable("citymustgrow.market.chest.capacity", menu.goods(), menu.capacity())
                    : Component.translatable("citymustgrow.market.chest.goods", menu.goods()), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, leftPos, topPos, 0.0F, 0.0F, imageWidth, TOP, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, leftPos, topPos + TOP, 0.0F, 126.0F, imageWidth, 96, 256, 256);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), TITLE_WIDTH), titleLabelX, titleLabelY, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
        var page = (menu.page() + 1) + "/" + menu.pages();
        int middle = (PREVIOUS_X + PAGE_BUTTON + NEXT_X) / 2;
        graphics.drawString(font, page, middle - font.width(page) / 2, PAGE_Y + 2, TEXT, false);
    }

    /** Over each good, small, how much the village holds when that is more than the slot shows. */
    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot, int mouseX, int mouseY) {
        super.renderSlot(graphics, slot, mouseX, mouseY);
        if (!menu.isStock(slot) || !slot.hasItem()) {
            return;
        }
        int amount = menu.amount(slot.getContainerSlot());
        if (amount <= slot.getItem().getCount()) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(slot.x, slot.y);
        graphics.pose().scale(0.5F, 0.5F);
        graphics.drawString(font, VillageBookScreen.abbreviate(amount), 1, 1, colour(slot.getItem(), amount), true);
        graphics.pose().popMatrix();
    }

    /** Emeralds are the village's treasury: the capacity is for goods. */
    private int colour(ItemStack stack, int amount) {
        long capacity = menu.capacity();
        if (capacity <= 0 || stack.is(Items.EMERALD)) {
            return PLENTY;
        }
        if (amount >= capacity) {
            return FULL;
        }
        return (long) amount * 100 >= capacity * NEARLY_FULL_PERCENT ? NEARLY_FULL : PLENTY;
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var lines = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot == null || !menu.isStock(hoveredSlot)) {
            return lines;
        }
        int amount = menu.amount(hoveredSlot.getContainerSlot());
        int capacity = menu.capacity();
        boolean limited = capacity > 0 && !stack.is(Items.EMERALD);
        var all = new java.util.ArrayList<>(lines);
        all.add((limited ? Component.translatable("citymustgrow.market.chest.held_of", amount, capacity)
                : Component.translatable("citymustgrow.market.chest.held", amount)).withStyle(ChatFormatting.GRAY));
        if (limited && amount >= capacity) {
            all.add(Component.translatable("citymustgrow.market.chest.full").withStyle(ChatFormatting.RED));
        }
        return all;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (search != null && search.isFocused() && !search.isMouseOver(event.x(), event.y())) {
            setFocused(null);
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) {
            int wanted = scrollY < 0 ? VillageChestMenu.NEXT_PAGE : VillageChestMenu.PREVIOUS_PAGE;
            if (wanted == VillageChestMenu.NEXT_PAGE ? menu.page() < menu.pages() - 1 : menu.page() > 0) {
                turn(wanted);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** While the search box is being typed in, keys are letters: not the inventory key, not hotbar swaps. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() != ESCAPE && search != null && search.isFocused()
                && (search.keyPressed(event) || search.canConsumeInput())) {
            return true;
        }
        return super.keyPressed(event);
    }

    private void turn(int button) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    /** The server does not know the player's language: it is sent the items whose name matches. */
    private void search(String text) {
        var connection = minecraft == null ? null : minecraft.getConnection();
        if (connection == null) {
            return;
        }
        var query = text.strip().toLowerCase(Locale.ROOT);
        var wanted = query.isEmpty() ? VillageChestSearch.EVERYTHING : new VillageChestSearch(true,
                BuiltInRegistries.ITEM.stream().filter(item -> matches(item, query))
                        .limit(VillageChestSearch.MAX_ITEMS).toList());
        connection.send(new ServerboundCustomPayloadPacket(wanted));
    }

    private static boolean matches(Item item, String query) {
        return item.getName().getString().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(item).getPath().contains(query);
    }
}
