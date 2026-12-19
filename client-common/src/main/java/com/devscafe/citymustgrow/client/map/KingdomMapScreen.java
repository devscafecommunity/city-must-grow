package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.client.quest.QuestWords;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The kingdom's map, whole (decision mapa-do-reino), laid out as Mount &amp; Blade lays its campaign
 * map: the map takes the screen, with its name and the zoom on top, the card of what is picked and
 * where the pointer is at the bottom; beside it, one section open at a time: the layers (each with
 * its icon, its whole description in the tooltip), the missions (a click finds one on the map), the
 * legend, and the minimap's settings.
 */
public final class KingdomMapScreen extends KitScreen {

    /** The side panel's sections, one open at a time. */
    public enum Section {
        LAYERS, QUESTS, LEGEND, MINIMAP;

        String key() {
            return "citymustgrow.map.section." + name().toLowerCase(Locale.ROOT);
        }
    }

    static final int SIDEBAR = 136;
    static final int CARD = 196;
    /** Pixels the zoom bar and the status line take over the top and the bottom of the map. */
    static final int OVER_TOP = 26;
    static final int OVER_BOTTOM = 28;
    /** The section open the last time the map was open. */
    private static Section lastOpen = Section.LAYERS;

    private final KingdomMaps maps;
    private final Optional<String> focus;
    private MapWidget map;
    private Section open = lastOpen;
    /** While the window is being built: a pick then needs no other build. */
    private boolean building;

    public KingdomMapScreen(KingdomMaps maps) {
        this(maps, Optional.empty());
    }

    /** The map, {@code focus} (a marker's key: a mission's, a village's) picked and in the middle. */
    public KingdomMapScreen(KingdomMaps maps, Optional<String> focus) {
        super(Component.translatable("item.citymustgrow.kingdom_map"));
        this.maps = maps;
        this.focus = focus;
        focus.filter(key -> key.startsWith("quest:") || key.startsWith("offer:")).ifPresent(key -> open = Section.QUESTS);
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
        if (map == null) {
            var player = Minecraft.getInstance().player;
            map = new MapWidget(ui, maps, player == null ? 0 : player.getX(), player == null ? 0 : player.getZ(), picked -> {
                if (!building) {
                    rebuild();
                }
            });
            building = true;
            focus.ifPresent(this::find);
            building = false;
        }
        map.grow();
        Box area = ui.stack(map, overlay(ui)).grow();
        Box side = ui.column().gap(2).width(Sizing.fixed(SIDEBAR)).height(Sizing.fill());
        Map<Section, Function<Ui, Widget>> bodies = Map.of(Section.LAYERS, this::layers, Section.QUESTS, this::quests,
                Section.LEGEND, this::legend, Section.MINIMAP, this::minimap);
        for (var section : Section.values()) {
            side.add(MapIcons.header(ui, Component.translatable(section.key()), section == open, () -> openSection(section))
                    .width(Sizing.fill()));
            if (section == open) {
                side.add(bodies.get(section).apply(ui).width(Sizing.fill()).height(Sizing.fill()));
            }
        }
        side.add(ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fill()));
        return ui.window(ui.row(area, side).gap(4).grow().alignAcross(Align.STRETCH));
    }

    private void openSection(Section section) {
        open = section;
        lastOpen = section;
        rebuild();
    }

    /** The section open (client tests). */
    public Section openSection() {
        return open;
    }

    /** Opens {@code section} (client tests). */
    public void show(Section section) {
        openSection(section);
    }

    /** How close the map is (pixels a block; client tests). */
    public double scale() {
        return map == null ? 0 : map.scale();
    }

    /** The key of the marker picked, if any (client tests). */
    public Optional<String> selected() {
        return map == null ? Optional.empty() : map.selected();
    }

    /** Picks the marker of {@code key} and brings it into sight; a mission being done is followed on the minimap. */
    public void find(String key) {
        map.select(Optional.of(key));
        // Close enough to read, in the upper part of the map, clear of the card at the bottom.
        map.atLeast(1);
        double lift = map.bounds().height() / 5.0 / map.scale();
        map.markers().stream().filter(marker -> marker.key().equals(key)).findFirst()
                .ifPresent(marker -> map.centre(marker.x(), marker.z() + lift));
        if (key.startsWith("quest:")) {
            maps.state().track(Optional.of(key));
        }
    }

    // Over the map: its name and the zoom, the card of what is picked, where the pointer is.

    private Widget overlay(Ui ui) {
        var zoom = ui.row(
                ui.framed(Frame.PLANK, ui.text(getTitle(), Tone.ON_WOOD)),
                ui.spacer().height(Sizing.fixed(1)),
                ui.button(Component.literal("-"), () -> map.zoom(-1)).enabled(() -> !MapZoom.farthest(map.scale()))
                        .<Widget>tooltip(Component.translatable("citymustgrow.map.zoom_out")).width(Sizing.fixed(16)),
                ui.framed(Frame.PAPER, ui.text(() -> Component.literal(MapZoom.label(map.scale())), Tone.INK).centered())
                        .padding(new com.devscafe.citymustgrow.ui.layout.Insets(3, 3, 2, 3)).width(Sizing.fixed(38)),
                ui.button(Component.literal("+"), () -> map.zoom(1)).enabled(() -> !MapZoom.closest(map.scale()))
                        .<Widget>tooltip(Component.translatable("citymustgrow.map.zoom_in")).width(Sizing.fixed(16)),
                MapIcons.button(ui, MarkerIcon.PLAYER, 0xFFFFFFFF, Component.translatable("citymustgrow.map.here"), this::centreOnPlayer),
                MapIcons.button(ui, MarkerIcon.LAND, 0xFF6E9A40, Component.translatable("citymustgrow.map.fit"), this::frameAll))
                .width(Sizing.fill());
        Box column = ui.column(zoom, ui.spacer()).padding(4).grow().alignAcross(Align.START);
        map.selected().ifPresent(key -> column.add(card(ui, key)));
        column.add(status(ui));
        return column;
    }

    private void centreOnPlayer() {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            map.centre(player.getX(), player.getZ());
        }
    }

    /** Frames the player and everything on the map. */
    private void frameAll() {
        var points = new ArrayList<double[]>();
        var player = Minecraft.getInstance().player;
        if (player != null) {
            points.add(new double[] {player.getX(), player.getZ()});
        }
        map.markers().forEach(marker -> points.add(new double[] {marker.x(), marker.z()}));
        map.frame(points, OVER_TOP, OVER_BOTTOM);
    }

    /** What is picked: its name and lines, and what can be done with it. */
    private Widget card(Ui ui, String key) {
        Supplier<Optional<MapMarker>> marker = () -> map.markers().stream().filter(found -> found.key().equals(key)).findFirst();
        Box card = ui.framed(Frame.PAPER).gap(1).width(Sizing.fixed(CARD));
        card.add(ui.row(MapIcons.icon(ui, marker.get().map(found -> found.kind().icon()).orElse(MarkerIcon.MARK),
                        () -> marker.get().map(MapMarker::colour).orElse(0xFF808080)),
                ui.text(() -> marker.get().map(MapMarker::label).orElse(Component.literal("-")), Tone.TITLE).width(Sizing.fill()),
                ui.button(Component.literal("\u00d7"), () -> map.select(Optional.empty()))
                        .<Widget>tooltip(Component.translatable("citymustgrow.map.card.close")).width(Sizing.fixed(14)))
                .width(Sizing.fill()));
        int lines = Math.min(3, marker.get().map(found -> found.details().size()).orElse(0));
        for (int line = 0; line < lines; line++) {
            int index = line;
            card.add(ui.text(() -> marker.get().map(MapMarker::details).filter(details -> details.size() > index)
                    .map(details -> details.get(index)).orElse(Component.empty()), Tone.INK).width(Sizing.fill()));
        }
        Box actions = ui.row(
                ui.button(Component.translatable("citymustgrow.map.card.centre"), () -> marker.get()
                        .ifPresent(found -> map.centre(found.x(), found.z()))).width(Sizing.fill()),
                ui.button(Component.translatable("citymustgrow.map.card.march"), () -> marker.get().flatMap(MapMarker::march)
                        .ifPresent(maps.state()::marchTo)).enabled(() -> marker.get().flatMap(MapMarker::march).isPresent())
                        .width(Sizing.fill())).width(Sizing.fill());
        if (key.startsWith("quest:")) {
            actions.add(ui.button(() -> Component.translatable(tracked(key) ? "citymustgrow.map.card.untrack" : "citymustgrow.map.card.track"),
                    () -> maps.state().track(tracked(key) ? Optional.empty() : Optional.of(key)))
                    .<Widget>tooltip(Component.translatable("citymustgrow.map.card.track.tip")).width(Sizing.fill()));
        }
        card.add(actions);
        return card;
    }

    private boolean tracked(String key) {
        return maps.state().tracked().map(MapMarkers::questKey).filter(key::equals).isPresent();
    }

    /** Where the pointer is (or the player), and the march. */
    private Widget status(Ui ui) {
        return ui.framed(Frame.PAPER, ui.row(ui.text(this::statusLine, Tone.INK).width(Sizing.fill()),
                        ui.button(Component.literal("\u00d7"), () -> maps.state().stop())
                                .enabled(() -> maps.state().destination().isPresent())
                                .<Widget>tooltip(Component.translatable("citymustgrow.map.stop")).width(Sizing.fixed(14))).width(Sizing.fill()))
                .padding(new com.devscafe.citymustgrow.ui.layout.Insets(2, 4, 2, 4)).width(Sizing.fill());
    }

    private Component statusLine() {
        var player = Minecraft.getInstance().player;
        var at = map.pointerWorld().orElseGet(() -> player == null ? new double[] {0, 0} : new double[] {player.getX(), player.getZ()});
        return Component.translatable("citymustgrow.map.cursor", (int) Math.floor(at[0]), (int) Math.floor(at[1]))
                .append("  ").append(marchLine());
    }

    // The side panel's sections.

    private Widget layers(Ui ui) {
        Box column = ui.column().gap(0);
        for (var group : MapLayer.Group.values()) {
            if (group.ordinal() > 0) {
                column.add(ui.gap(2));
            }
            MapLayer.of(group).forEach(layer -> column.add(MapIcons.toggle(ui, layer, () -> maps.settings().shows(layer), on -> {
                maps.settings().show(layer, on);
                maps.saveSettings();
            }).width(Sizing.fill())));
        }
        return column;
    }

    private Widget quests(Ui ui) {
        Supplier<List<KingdomMap.QuestPin>> pins = () -> maps.state().map().quests();
        if (pins.get().isEmpty()) {
            return ui.framed(Frame.INSET, ui.text(Component.translatable("citymustgrow.map.quests.none"), Tone.MUTED).wrap()
                    .width(Sizing.fill()));
        }
        return ui.list(pins, MapIcons.ROW + 1, (pin, index) -> {
            var kind = pin.offered() ? MarkerKinds.QUEST_OFFER : MarkerKinds.quest(pin.source());
            var title = QuestWords.of(pin.title());
            return ui.listRow(MapIcons.icon(ui, kind.icon(), () -> 0xFF000000 | kind.colour()),
                    ui.text(title, pin.offered() ? Tone.MUTED : Tone.INK).width(Sizing.fill()))
                    .tooltipLines(() -> List.of(title, Component.translatable(pin.offered() ? "citymustgrow.map.quest.offered"
                            : "citymustgrow.map.quest.of", pin.giver(), pin.village())));
        }).selected(pin -> map.selected().filter(MapMarkers.questKey(pin)::equals).isPresent())
                .onPick(pin -> find(MapMarkers.questKey(pin)));
    }

    private Widget legend(Ui ui) {
        return ui.list(MapLegend::entries, MapIcons.ROW + 1, (entry, index) -> ui.listRow(
                MapIcons.icon(ui, entry.icon(), entry::colour), ui.text(Component.translatable(entry.key()), Tone.INK).width(Sizing.fill())));
    }

    private Widget minimap(Ui ui) {
        var settings = maps.settings();
        Box column = ui.column().gap(0);
        column.add(ui.check(Component.translatable("citymustgrow.map.layer.minimap"), () -> settings.minimap, on -> {
            settings.minimap = on;
            maps.saveSettings();
        }), ui.check(Component.translatable("citymustgrow.map.layer.rotate"), () -> settings.rotate, on -> {
            settings.rotate = on;
            maps.saveSettings();
        }), ui.check(Component.translatable("citymustgrow.map.layer.coordinates"), () -> settings.coordinates, on -> {
            settings.coordinates = on;
            maps.saveSettings();
        }), ui.row(ui.button(() -> Component.translatable("citymustgrow.map.size." + settings.size), () -> {
            settings.size = (settings.size + 1) % MapSettings.SIZES.length;
            maps.saveSettings();
        }).width(Sizing.fill()), ui.button(Component.literal("-"), () -> zoomMinimap(1 / 1.5)).width(Sizing.fixed(16)),
                ui.button(Component.literal("+"), () -> zoomMinimap(1.5)).width(Sizing.fixed(16))).width(Sizing.fill()));
        return column;
    }

    private void zoomMinimap(double factor) {
        var settings = maps.settings();
        settings.minimapScale = Math.clamp(settings.minimapScale * factor, 0.25, 4);
        maps.saveSettings();
    }

    private Component marchLine() {
        var state = maps.state();
        var player = Minecraft.getInstance().player;
        if (state.destination().isEmpty() || player == null) {
            return Component.translatable("citymustgrow.map.no_march");
        }
        var place = state.destination().get();
        var name = place.name().isEmpty() ? Component.translatable("citymustgrow.map.destination") : Component.literal(place.name());
        return state.step(player.getX(), player.getZ())
                .<Component>map(step -> Component.translatable("citymustgrow.map.march", name, (int) Math.round(step.remaining()),
                        Component.translatable("citymustgrow.map.compass." + step.bearing(player.getX(), player.getZ()))))
                .orElse(name);
    }
}
