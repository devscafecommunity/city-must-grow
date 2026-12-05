package com.devscafe.citymustgrow.client.request;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.protocol.RequestClose;
import com.devscafe.citymustgrow.protocol.RequestState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A villager's requests: what it makes from real materials (each with the fee of its four
 * grades), the rare enchantment to add, and what is waiting to be collected. A click on a grade
 * asks for the item at that grade; a click on Collect takes a finished one. The screen only asks:
 * the server decides and answers with the state as it now stands ({@link #update}).
 */
public final class RequestScreen extends Screen {

    static final int WIDTH = 360;
    static final int HEIGHT = 232;
    private static final int OPTIONS_TOP = 54;
    private static final int ROW = 24;
    static final int VISIBLE_ROWS = 4;
    private static final int DELIVERIES_TOP = OPTIONS_TOP + VISIBLE_ROWS * ROW + 14;
    private static final int DELIVERY_ROW = 14;
    static final int VISIBLE_DELIVERIES = 3;
    private static final int GRADES_X = 166;
    private static final int GRADE_WIDTH = 44;
    private static final int GRADE_GAP = 3;
    private static final int BUTTON_HEIGHT = 16;
    private static final int PANEL = 0xE0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;
    private static final int GOOD = 0xFF77DD77;
    private static final int BAD = 0xFFFF6666;
    private static final int RARE = 0xFF7CB8FF;
    private static final int BUTTON = 0xFF3A3A3A;
    private static final int BUTTON_HOVER = 0xFF5A5A5A;
    private static final int BUTTON_OFF = 0xFF262626;
    private static final int BUTTON_ON = 0xFF2F5F8F;

    private final Consumer<CustomPacketPayload> server;
    private RequestState state;
    private String chosenRare = "";
    private int scroll;
    private boolean closedByServer;

    public RequestScreen(RequestState state, Consumer<CustomPacketPayload> server) {
        super(VillageNames.job(state.profession()));
        this.state = state;
        this.server = server;
    }

    /** The server's answer to an action: the screen as it now stands. */
    public void update(RequestState latest) {
        state = latest;
        scroll = Math.clamp(scroll, 0, maxScroll());
        if (!chosenRare.isEmpty() && state.rare().stream().noneMatch(rare -> rare.enchantment().equals(chosenRare))) {
            chosenRare = "";
        }
    }

    /** The server closed the screen (the player walked away, the villager is gone). */
    public void closeByServer() {
        closedByServer = true;
        onClose();
    }

    public RequestState state() {
        return state;
    }

    /** The rare enchantment that would be asked for, empty for none. */
    public String chosenRare() {
        return chosenRare;
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !state.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }

    @Override
    public void removed() {
        if (!closedByServer) {
            server.accept(RequestClose.INSTANCE);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = left();
        int top = top();
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.drawString(font, Component.translatable("citymustgrow.requests.title", VillageNames.job(state.profession()),
                state.level()), left + 6, top + 6, TITLE);
        var limits = state.limits();
        graphics.drawString(font, Component.translatable("citymustgrow.requests.purse", state.purse())
                .append("   ").append(Component.translatable("citymustgrow.requests.queue", limits.queueUsed(), limits.queueCap()))
                .append("   ").append(Component.translatable("citymustgrow.requests.week", limits.villagerWeekUsed(),
                        limits.villagerWeekCap(), limits.playerWeekUsed(), limits.playerWeekCap())), left + 6, top + 18, TEXT);
        List<Component> tooltip = rareRow(graphics, left, top + 32, mouseX, mouseY);
        if (state.options().isEmpty()) {
            graphics.drawString(font, Component.translatable("citymustgrow.requests.empty"), left + 6, top + OPTIONS_TOP + 4, MUTED);
        }
        for (int row = 0; row < VISIBLE_ROWS && scroll + row < state.options().size(); row++) {
            var hovered = optionRow(graphics, state.options().get(scroll + row), left, top + OPTIONS_TOP + row * ROW, mouseX, mouseY);
            tooltip = hovered != null ? hovered : tooltip;
        }
        graphics.drawString(font, Component.translatable("citymustgrow.requests.deliveries"), left + 6, top + DELIVERIES_TOP - 11, MUTED);
        for (int row = 0; row < VISIBLE_DELIVERIES && row < state.deliveries().size(); row++) {
            deliveryRow(graphics, state.deliveries().get(row), left, top + DELIVERIES_TOP + row * DELIVERY_ROW, mouseX, mouseY);
        }
        footer(graphics, left, top);
        if (tooltip != null) {
            graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        }
    }

    /** The rare enchantment buttons; returns the tooltip of the one the mouse is over. */
    private List<Component> rareRow(GuiGraphics graphics, int left, int y, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("citymustgrow.requests.extra"), left + 6, y + 4, MUTED);
        List<Component> tooltip = null;
        int x = left + 50;
        for (var rare : state.rare()) {
            int width = 78;
            boolean on = rare.enchantment().equals(chosenRare);
            boolean hover = !rare.locked() && inside(mouseX, mouseY, x, y, width, BUTTON_HEIGHT);
            graphics.fill(x, y, x + width, y + BUTTON_HEIGHT, rare.locked() ? BUTTON_OFF : on ? BUTTON_ON : hover ? BUTTON_HOVER : BUTTON);
            graphics.drawCenteredString(font, font.plainSubstrByWidth(rareName(rare.enchantment()).getString() + " +" + rare.surcharge(), width - 4),
                    x + width / 2, y + 4, rare.locked() ? MUTED : RARE);
            if (inside(mouseX, mouseY, x, y, width, BUTTON_HEIGHT)) {
                tooltip = rare.locked()
                        ? List.of(Component.translatable("citymustgrow.requests.rare.locked", rare.minLevel()))
                        : List.of(Component.translatable("citymustgrow.requests.rare.tip", rareName(rare.enchantment()), rare.level(), rare.surcharge()));
            }
            x += width + 4;
        }
        return tooltip;
    }

    private List<Component> optionRow(GuiGraphics graphics, RequestState.Option option, int left, int y, int mouseX, int mouseY) {
        var item = VillageNames.item(option.item());
        if (item != Items.AIR) {
            graphics.renderItem(new ItemStack(item), left + 6, y + 3);
        }
        var name = VillageNames.material(option.item());
        graphics.drawString(font, font.plainSubstrByWidth(name.getString(), 134), left + 26, y + 2, option.locked() ? MUTED : TEXT);
        graphics.drawString(font, font.plainSubstrByWidth(option.locked()
                ? Component.translatable("citymustgrow.requests.locked", option.minLevel()).getString()
                : materialsText(option), 134), left + 26, y + 12, option.locked() ? BAD : enough(option) ? GOOD : MUTED);
        List<Component> tooltip = null;
        for (int grade = 0; grade < option.grades().size(); grade++) {
            var g = option.grades().get(grade);
            int x = left + GRADES_X + grade * (GRADE_WIDTH + GRADE_GAP);
            boolean enabled = !option.locked();
            boolean hover = enabled && inside(mouseX, mouseY, x, y + 3, GRADE_WIDTH, BUTTON_HEIGHT);
            graphics.fill(x, y + 3, x + GRADE_WIDTH, y + 3 + BUTTON_HEIGHT, enabled ? (hover ? BUTTON_HOVER : BUTTON) : BUTTON_OFF);
            graphics.drawCenteredString(font, Long.toString(fee(option, grade)), x + GRADE_WIDTH / 2, y + 7,
                    !enabled ? MUTED : state.purse() >= fee(option, grade) ? TEXT : BAD);
            if (inside(mouseX, mouseY, x, y + 3, GRADE_WIDTH, BUTTON_HEIGHT)) {
                tooltip = List.of(Component.translatable("citymustgrow.requests.grade.tip", grade + 1, g.minLevels(), g.maxLevels()),
                        Component.translatable("citymustgrow.requests.fee.tip", fee(option, grade)));
            }
        }
        return tooltip;
    }

    private void deliveryRow(GuiGraphics graphics, RequestState.Delivery delivery, int left, int y, int mouseX, int mouseY) {
        var item = VillageNames.material(delivery.item());
        var text = delivery.ready()
                ? Component.translatable("citymustgrow.requests.ready", item, delivery.levels())
                : Component.translatable("citymustgrow.requests.working", item, delivery.readyIn() / 20 + 1);
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), 250), left + 6, y + 3, delivery.ready() ? GOOD : MUTED);
        int x = left + WIDTH - 66;
        boolean hover = delivery.ready() && inside(mouseX, mouseY, x, y, 60, BUTTON_HEIGHT - 2);
        graphics.fill(x, y, x + 60, y + BUTTON_HEIGHT - 2, delivery.ready() ? (hover ? BUTTON_HOVER : BUTTON) : BUTTON_OFF);
        graphics.drawCenteredString(font, Component.translatable("citymustgrow.requests.collect"), x + 30, y + 3,
                delivery.ready() ? TEXT : MUTED);
    }

    private void footer(GuiGraphics graphics, int left, int top) {
        var notice = state.notice();
        if (notice.present()) {
            var text = notice.done()
                    ? Component.translatable(notice.key(), VillageNames.material(notice.item()), notice.number())
                    : Component.translatable(notice.key());
            graphics.drawString(font, text, left + 6, top + HEIGHT - 24, notice.done() ? GOOD : BAD);
        }
        graphics.drawString(font, Component.translatable("citymustgrow.requests.hint"), left + 6, top + HEIGHT - 12, MUTED);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            int left = left();
            int top = top();
            int x = left + 50;
            for (var rare : state.rare()) {
                if (!rare.locked() && inside(event.x(), event.y(), x, top + 32, 78, BUTTON_HEIGHT)) {
                    chosenRare = rare.enchantment().equals(chosenRare) ? "" : rare.enchantment();
                    click();
                    return true;
                }
                x += 82;
            }
            for (int row = 0; row < VISIBLE_ROWS && scroll + row < state.options().size(); row++) {
                var option = state.options().get(scroll + row);
                for (int grade = 0; grade < option.grades().size() && !option.locked(); grade++) {
                    int gx = left + GRADES_X + grade * (GRADE_WIDTH + GRADE_GAP);
                    if (inside(event.x(), event.y(), gx, top + OPTIONS_TOP + row * ROW + 3, GRADE_WIDTH, BUTTON_HEIGHT)) {
                        act(RequestAction.place(option.item(), grade, chosenRare));
                        return true;
                    }
                }
            }
            for (int row = 0; row < VISIBLE_DELIVERIES && row < state.deliveries().size(); row++) {
                var delivery = state.deliveries().get(row);
                if (delivery.ready() && inside(event.x(), event.y(), left + WIDTH - 66, top + DELIVERIES_TOP + row * DELIVERY_ROW, 60,
                        BUTTON_HEIGHT - 2)) {
                    act(RequestAction.collect(delivery.id()));
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = Math.clamp(scroll - (long) Math.signum(vertical), 0, maxScroll());
        return true;
    }

    private void act(RequestAction action) {
        click();
        server.accept(action);
    }

    private void click() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    /** What an option's grade costs: the grade's fee plus the rare enchantment's, if one is chosen. */
    long fee(RequestState.Option option, int grade) {
        long extra = state.rare().stream().filter(rare -> rare.enchantment().equals(chosenRare)).mapToLong(RequestState.Rare::surcharge)
                .findFirst().orElse(0);
        return option.grades().get(grade).fee() + extra;
    }

    private static boolean enough(RequestState.Option option) {
        return option.materials().stream().allMatch(material -> material.held() >= material.need());
    }

    private static String materialsText(RequestState.Option option) {
        var parts = new ArrayList<String>();
        option.materials().forEach(material -> parts.add(material.need() + "× " + VillageNames.material(material.item()).getString()));
        return String.join(", ", parts);
    }

    static Component rareName(String enchantment) {
        int colon = enchantment.indexOf(':');
        var namespace = colon < 0 ? "minecraft" : enchantment.substring(0, colon);
        var path = colon < 0 ? enchantment : enchantment.substring(colon + 1);
        return Component.translatable("enchantment." + namespace + "." + path);
    }

    private int maxScroll() {
        return Math.max(0, state.options().size() - VISIBLE_ROWS);
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
}
