package com.devscafe.citymustgrow.client.request;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.RequestAction;
import com.devscafe.citymustgrow.protocol.RequestClose;
import com.devscafe.citymustgrow.protocol.RequestState;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * A villager's requests: what it makes from real materials (each with the fee of its four
 * grades), the rare enchantment to add, and what is waiting to be collected. A click on a grade
 * asks for the item at that grade; a click on Collect takes a finished one. The screen only asks:
 * the server decides and answers with the state as it now stands ({@link #update}). Built with the
 * UI kit (docs/decisions/ui-kit.md).
 */
public final class RequestScreen extends KitScreen {

    private static final int ROW = 24;
    private static final int DELIVERY_ROW = 18;
    private static final int GRADE = 40;
    private static final int COLLECT = 60;

    private final Consumer<CustomPacketPayload> server;
    private RequestState state;
    private String chosenRare = "";
    private boolean closedByServer;

    public RequestScreen(RequestState state, Consumer<CustomPacketPayload> server) {
        super(VillageNames.job(state.profession()));
        this.state = state;
        this.server = server;
    }

    /** The server's answer to an action: the screen as it now stands. */
    public void update(RequestState latest) {
        boolean sameRares = latest.rare().equals(state.rare());
        state = latest;
        if (!chosenRare.isEmpty() && state.rare().stream().noneMatch(rare -> rare.enchantment().equals(chosenRare))) {
            chosenRare = "";
        }
        if (!sameRares) {
            rebuild();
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
    protected int maxWidth() {
        return 360;
    }

    @Override
    protected int maxHeight() {
        return 250;
    }

    @Override
    protected Widget build(Ui ui) {
        var limits = ui.framed(Frame.PAPER, ui.text(() -> {
            var limit = state.limits();
            return Component.translatable("citymustgrow.requests.purse", state.purse())
                    .append("   ").append(Component.translatable("citymustgrow.requests.queue", limit.queueUsed(), limit.queueCap()))
                    .append("   ").append(Component.translatable("citymustgrow.requests.week", limit.villagerWeekUsed(),
                            limit.villagerWeekCap(), limit.playerWeekUsed(), limit.playerWeekCap()));
        }, Tone.INK).width(Sizing.fill())).width(Sizing.fill());
        var rares = ui.row(ui.muted(Component.translatable("citymustgrow.requests.extra"))).width(Sizing.fill());
        rares.alignAcross(Align.CENTER);
        for (var rare : state.rare()) {
            var label = Component.empty().append(rareName(rare.enchantment())).append(" +" + rare.surcharge());
            rares.add(rare.locked()
                    ? ui.muted(label).tooltip(Component.translatable("citymustgrow.requests.rare.locked", rare.minLevel()))
                    : ui.check(label, () -> rare.enchantment().equals(chosenRare),
                            on -> chosenRare = on ? rare.enchantment() : "")
                            .tooltip(Component.translatable("citymustgrow.requests.rare.tip", rareName(rare.enchantment()),
                                    rare.level(), rare.surcharge())));
        }
        var options = ui.stack(ui.list(state::options, ROW, (option, index) -> option(ui, option)).grow(),
                ui.text(() -> state.options().isEmpty() ? Component.translatable("citymustgrow.requests.empty") : Component.empty(),
                        Tone.MUTED).padding(6).width(Sizing.fill()).height(Sizing.fill())).grow();
        var deliveries = ui.list(state::deliveries, DELIVERY_ROW, (delivery, index) -> delivery(ui, delivery))
                .height(Sizing.fixed(DELIVERY_ROW * 3 + ui.theme().inside(Frame.INSET).vertical()));
        var notice = ui.text(this::notice, Tone.INK).tone(() -> state.notice().done() ? Tone.GOOD : Tone.ALARM).width(Sizing.fill());
        return ui.window(ui.header(Component.translatable("citymustgrow.requests.title", VillageNames.job(state.profession()),
                        state.level())), limits, rares, options, ui.muted(Component.translatable("citymustgrow.requests.deliveries")),
                deliveries, notice,
                ui.footer(ui.muted(Component.translatable("citymustgrow.requests.hint")).width(Sizing.fill()),
                        ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    /** An option: its icon, its name and materials (or why it is locked), and a button for each grade with its fee. */
    private Widget option(Ui ui, RequestState.Option option) {
        var name = VillageNames.material(option.item());
        var about = ui.column(ui.text(name, option.locked() ? Tone.MUTED : Tone.INK).width(Sizing.fill()),
                ui.text(option.locked() ? Component.translatable("citymustgrow.requests.locked", option.minLevel())
                        : Component.literal(materialsText(option)), option.locked() ? Tone.ALARM : enough(option) ? Tone.GOOD : Tone.MUTED)
                        .width(Sizing.fill())).width(Sizing.fill());
        var row = ui.listRow(ui.item(new ItemStack(VillageNames.item(option.item()))), about);
        row.alignAcross(Align.CENTER);
        for (int grade = 0; grade < option.grades().size(); grade++) {
            int chosen = grade;
            var g = option.grades().get(grade);
            row.add(ui.button(() -> Component.literal(Long.toString(fee(option, chosen))),
                            () -> server.accept(RequestAction.place(option.item(), chosen, chosenRare)))
                    .enabled(() -> !option.locked())
                    .tooltipLines(() -> List.of(Component.translatable("citymustgrow.requests.grade.tip", chosen + 1, g.minLevels(),
                                    g.maxLevels()), Component.translatable("citymustgrow.requests.fee.tip", fee(option, chosen))
                            .withStyle(state.purse() >= fee(option, chosen) ? ChatFormatting.GRAY : ChatFormatting.RED)))
                    .width(Sizing.fixed(GRADE)));
        }
        return row;
    }

    /** Something being made or made: what, and Collect once it is ready. */
    private Widget delivery(Ui ui, RequestState.Delivery delivery) {
        var item = VillageNames.material(delivery.item());
        var text = delivery.ready()
                ? Component.translatable("citymustgrow.requests.ready", item, delivery.levels())
                : Component.translatable("citymustgrow.requests.working", item, delivery.readyIn() / 20 + 1);
        var row = ui.listRow(ui.text(text, delivery.ready() ? Tone.GOOD : Tone.MUTED).width(Sizing.fill()),
                ui.button(Component.translatable("citymustgrow.requests.collect"),
                        () -> server.accept(RequestAction.collect(delivery.id()))).enabled(delivery::ready).width(Sizing.fixed(COLLECT)));
        row.alignAcross(Align.CENTER);
        return row;
    }

    /** What came of the last action, if anything. */
    private Component notice() {
        var notice = state.notice();
        if (!notice.present()) {
            return Component.empty();
        }
        return notice.done()
                ? Component.translatable(notice.key(), VillageNames.material(notice.item()), notice.number())
                : Component.translatable(notice.key());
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

}
