package com.devscafe.citymustgrow.client.cartography;

import com.devscafe.citymustgrow.client.map.MapPainter;
import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.HandAct;
import com.devscafe.citymustgrow.protocol.HandView;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.network.chat.Component;

/**
 * The Cartographer's Hand (decision mao-do-cartografo): the plan of the village the player governs,
 * the map taking the window and, beside it, one section at a time: the land (zones to mark, roads to
 * draw), what to build next (pin a building, at a spot or where the village proposes), the lot
 * picked on the map (improve it, take it down), the order of the needs, and why the works wait. Every
 * order goes to the server, which rules it and sends the plan back with its ruling.
 */
public final class HandScreen extends KitScreen {

    /** The side panel's sections, one open at a time. */
    public enum Section {
        LAND, BUILD, LOT, NEEDS, WHY;

        String key() {
            return "citymustgrow.hand.section." + name().toLowerCase(Locale.ROOT);
        }
    }

    static final int SIDEBAR = 150;
    private static final int ROW = 12;

    private HandView view;
    private final Consumer<HandAct> send;
    private final Optional<MapPainter> painter;
    private final String dimension;
    private final HandMap.State state = new HandMap.State();
    private HandMap map;
    private Section open = Section.LAND;

    public HandScreen(HandView view, Consumer<HandAct> send, Optional<MapPainter> painter, String dimension) {
        super(Component.translatable("citymustgrow.hand.title", view.village()));
        this.view = view;
        this.send = send;
        this.painter = painter;
        this.dimension = dimension;
    }

    /** The plan shown (client tests). */
    public HandView view() {
        return view;
    }

    /** The server sent the plan again: shown in place, the map where it was. */
    public void update(HandView fresh) {
        if (fresh.ruled(view.verdict()).opening(view.open()).equals(view)) {
            return; // the same plan, only without the last ruling: the ruling stays on the screen
        }
        this.view = fresh;
        state.selected = state.selected.flatMap(picked -> fresh.lots().stream().filter(lot -> HandMap.same(lot, picked)).findFirst());
        rebuild();
    }

    /** Opens {@code section} (client tests). */
    public void show(Section section) {
        open = section;
        rebuild();
    }

    /** Takes up {@code tool}, with the zone kind {@code kind} for zones (client tests drive the buttons the same way). */
    public void use(HandTool tool, HandView.ZoneKind kind) {
        state.tool = tool;
        state.kind = kind;
        state.roadStart = Optional.empty();
        rebuild();
    }

    /** The tool in hand (client tests). */
    public HandTool tool() {
        return state.tool;
    }

    /** The map, for a client test that clicks on it. */
    public Widget map() {
        return map;
    }

    /** The lot picked on the map, if any. */
    public Optional<HandView.LotLine> selected() {
        return state.selected;
    }

    /** Where the map shows the column ({@code x}, {@code z}), in GUI pixels (client tests click there). */
    public double[] onScreen(double x, double z) {
        return map.mapView().toScreen(x, z);
    }

    @Override
    protected int maxWidth() {
        return 2000;
    }

    @Override
    protected int maxHeight() {
        return 2000;
    }

    @Override
    protected Widget build(Ui ui) {
        map = new HandMap(ui, () -> view, state, send, painter, dimension);
        map.grow();
        Box side = ui.column().gap(2).width(Sizing.fixed(SIDEBAR)).height(Sizing.fill());
        side.add(ui.tabs(List.of(Section.values()).stream().map(section -> (Component) Component.translatable(section.key())).toList(),
                open::ordinal, index -> show(Section.values()[index])).width(Sizing.fill()));
        Map<Section, Function<Ui, Widget>> bodies = Map.of(Section.LAND, this::land, Section.BUILD, this::building,
                Section.LOT, this::lot, Section.NEEDS, this::needs, Section.WHY, this::why);
        side.add(bodies.get(open).apply(ui).width(Sizing.fill()).height(Sizing.fill()));
        side.add(ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fill()));
        Box area = ui.column(ui.framed(Frame.PLANK, ui.text(getTitle(), Tone.ON_WOOD)).width(Sizing.fill()), map,
                ui.framed(Frame.PAPER, ui.text(this::status, Tone.INK).width(Sizing.fill())).padding(2).width(Sizing.fill()))
                .gap(2).grow();
        return ui.window(ui.row(area, side).gap(4).grow().alignAcross(Align.STRETCH));
    }

    // The side panel's sections.

    private Widget land(Ui ui) {
        Box column = ui.column().gap(1);
        var kinds = HandView.ZoneKind.values();
        for (int i = 0; i < kinds.length; i += 2) {
            Box row = ui.row().gap(1).width(Sizing.fill());
            for (int j = i; j < Math.min(kinds.length, i + 2); j++) {
                var kind = kinds[j];
                row.add(ui.button(() -> chosen(state.tool == HandTool.ZONE && state.kind == kind, zoneName(kind)),
                        () -> use(HandTool.ZONE, kind)).width(Sizing.fill()));
            }
            column.add(row);
        }
        column.add(ui.row(ui.button(() -> chosen(state.tool == HandTool.ERASE, Component.translatable("citymustgrow.hand.tool.erase")),
                        () -> use(HandTool.ERASE, state.kind)).width(Sizing.fill()),
                ui.button(() -> chosen(state.tool == HandTool.ROAD, Component.translatable("citymustgrow.hand.tool.road")),
                        () -> use(HandTool.ROAD, state.kind)).width(Sizing.fill())).gap(1).width(Sizing.fill()));
        column.add(ui.muted(Component.translatable("citymustgrow.hand.roads")));
        if (view.roads().isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.hand.roads.none"), Tone.MUTED));
        } else {
            column.add(ui.list(view::roads, ROW, (road, index) -> ui.listRow(
                    ui.text(Component.translatable("citymustgrow.hand.road", road.fromX(), road.fromZ(), road.toX(), road.toZ(), road.percent()),
                            Tone.INK).width(Sizing.fill()),
                    ui.button(Component.literal("\u00d7"), () -> send.accept(HandAct.cancelRoad(index))).width(Sizing.fixed(12)))).grow());
        }
        return column;
    }

    private Widget building(Ui ui) {
        Box column = ui.column().gap(1);
        var pin = view.pin();
        column.add(ui.text(pin.pinned() ? Component.translatable(pin.waiting() ? "citymustgrow.hand.pinned.waiting" : "citymustgrow.hand.pinned",
                buildingName(pin.building())) : Component.translatable("citymustgrow.hand.pinned.none"), pin.waiting() ? Tone.ALARM : Tone.INK)
                .wrap().width(Sizing.fill()));
        column.add(ui.list(view::pinnable, ROW, (building, index) -> ui.listRow(ui.text(buildingName(building), Tone.INK).width(Sizing.fill())))
                .selected(building -> state.choice.filter(building::equals).isPresent())
                .onPick(building -> state.choice = Optional.of(building))
                .grow());
        column.add(ui.row(ui.button(Component.translatable("citymustgrow.hand.pin"), () -> state.choice
                                .ifPresent(building -> send.accept(HandAct.pin(building, false, 0, 0))))
                        .enabled(() -> state.choice.isPresent()).width(Sizing.fill()),
                ui.button(() -> chosen(state.tool == HandTool.SPOT, Component.translatable("citymustgrow.hand.pin.spot")),
                        () -> use(HandTool.SPOT, state.kind)).enabled(() -> state.choice.isPresent()).width(Sizing.fill()))
                .gap(1).width(Sizing.fill()));
        column.add(ui.row(ui.button(Component.translatable("citymustgrow.hand.approve"), () -> HandGeometry.proposal(view)
                                .ifPresent(lot -> {
                                    var middle = HandGeometry.middle(lot);
                                    send.accept(HandAct.pin(view.pin().building(), true, middle[0], middle[1]));
                                }))
                        .enabled(() -> HandGeometry.proposal(view).isPresent() && !view.pin().spot())
                        .<Widget>tooltip(Component.translatable("citymustgrow.hand.approve.tip")).width(Sizing.fill()),
                ui.button(Component.translatable("citymustgrow.hand.unpin"), () -> send.accept(HandAct.unpin()))
                        .enabled(() -> view.pin().pinned()).width(Sizing.fill()))
                .gap(1).width(Sizing.fill()));
        return column;
    }

    private Widget lot(Ui ui) {
        Box column = ui.column().gap(2);
        if (state.selected.isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.hand.lot.none"), Tone.MUTED).wrap().width(Sizing.fill()));
            return column;
        }
        var lot = state.selected.get();
        column.add(ui.text(buildingName(lot.building()), Tone.TITLE).width(Sizing.fill()));
        column.add(ui.muted(Component.translatable("citymustgrow.hand.lot." + lot.kind().name().toLowerCase(Locale.ROOT))));
        column.add(ui.muted(Component.translatable("citymustgrow.hand.lot.size", lot.width(), lot.depth(), lot.x(), lot.z())));
        if (!lot.upgrade().isEmpty()) {
            column.add(ui.muted(Component.translatable("citymustgrow.hand.upgrade.into", buildingName(lot.upgrade()))).wrap()
                    .width(Sizing.fill()));
        }
        column.add(ui.button(Component.translatable(lot.upgrade().isEmpty() ? "citymustgrow.hand.upgrade.none" : "citymustgrow.hand.upgrade"),
                () -> send.accept(HandAct.upgrade(lot.x(), lot.z()))).enabled(() -> !lot.upgrade().isEmpty()).width(Sizing.fill()));
        column.add(ui.button(Component.translatable(lot.ordered() ? "citymustgrow.hand.demolish.cancel" : "citymustgrow.hand.demolish"),
                () -> send.accept(HandAct.demolish(lot.x(), lot.z()))).enabled(() -> lot.demolish() || lot.ordered())
                .<Widget>tooltip(Component.translatable("citymustgrow.hand.demolish.tip")).width(Sizing.fill()));
        return column;
    }

    private Widget needs(Ui ui) {
        Box column = ui.column().gap(1);
        column.add(ui.list(view::needs, ROW + 2, (need, index) -> ui.listRow(
                ui.text(VillageNames.need(need.need()), need.wanted() ? Tone.INK : Tone.MUTED).width(Sizing.fill()),
                ui.button(Component.literal("+"), () -> send.accept(HandAct.prioritise(need.need(), -1)))
                        .<Widget>tooltip(Component.translatable("citymustgrow.hand.need.up")).width(Sizing.fixed(12)),
                ui.button(Component.literal("-"), () -> send.accept(HandAct.prioritise(need.need(), 1)))
                        .<Widget>tooltip(Component.translatable("citymustgrow.hand.need.down")).width(Sizing.fixed(12)))
                .tooltipLines(() -> need.answer().isEmpty() ? List.of(Component.translatable("citymustgrow.hand.need.no_answer"))
                        : List.of(Component.translatable("citymustgrow.hand.need.answer", buildingName(need.answer()))))).grow());
        column.add(ui.button(Component.translatable("citymustgrow.hand.needs.reset"), () -> send.accept(HandAct.resetPriorities()))
                .width(Sizing.fill()));
        return column;
    }

    private Widget why(Ui ui) {
        Box column = ui.column().gap(1);
        var pin = view.pin();
        if (pin.pinned() && pin.waiting()) {
            column.add(ui.text(Component.translatable("citymustgrow.hand.why.pin_waiting", buildingName(pin.building())), Tone.ALARM)
                    .wrap().width(Sizing.fill()));
        }
        if (view.why().isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.hand.why.none"), Tone.MUTED).wrap().width(Sizing.fill()));
            return column;
        }
        column.add(ui.list(view::why, ROW * 2, (line, index) -> ui.listRow(ui.column(
                ui.text(buildingName(line.building()), Tone.INK).width(Sizing.fill()),
                ui.text(Component.translatable("citymustgrow.hand.outcome." + line.outcome()),
                        "started".equals(line.outcome()) ? Tone.GOOD : Tone.ALARM).width(Sizing.fill())).gap(0).width(Sizing.fill()))).grow());
        return column;
    }

    /** The footer: the last ruling, else what the tool in hand does, and where the pointer is. */
    private Component status() {
        var where = map == null ? Optional.<int[]>empty() : map.pointerColumn();
        Component said = view.verdict().isEmpty() ? Component.translatable("citymustgrow.hand.hint." + state.tool.name().toLowerCase(Locale.ROOT))
                : Component.translatable("citymustgrow.hand.verdict." + view.verdict().toLowerCase(Locale.ROOT));
        return where.<Component>map(at -> Component.empty().append(said).append("  ").append(
                Component.translatable("citymustgrow.map.cursor", at[0], at[1]))).orElse(said);
    }

    private static Component chosen(boolean on, Component label) {
        return on ? Component.literal("\u25b6 ").append(label) : label;
    }

    static Component buildingName(String id) {
        return VillageNames.building(id);
    }

    static Component zoneName(HandView.ZoneKind kind) {
        return Component.translatable("citymustgrow.hand.zone." + kind.name().toLowerCase(Locale.ROOT));
    }
}
