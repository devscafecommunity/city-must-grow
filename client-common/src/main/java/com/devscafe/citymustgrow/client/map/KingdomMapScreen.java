package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * The kingdom's map, whole (decision mapa-do-reino): the map itself, and beside it what it shows
 * (each layer on or off), the minimap's settings, and the march. Mount &amp; Blade's campaign map
 * and Civilization's are the models: villages, kingdoms and their borders, roads and the caravans'
 * routes, and the way to where the player wants to go.
 */
public final class KingdomMapScreen extends KitScreen {

    private static final int SIDEBAR = 124;

    private final KingdomMaps maps;
    private MapWidget map;

    public KingdomMapScreen(KingdomMaps maps) {
        super(Component.translatable("item.citymustgrow.kingdom_map"));
        this.maps = maps;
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
        var player = Minecraft.getInstance().player;
        var settings = maps.settings();
        if (map == null) {
            map = new MapWidget(ui, maps, player == null ? 0 : player.getX(), player == null ? 0 : player.getZ());
        }
        map.width(Sizing.fill());
        map.height(Sizing.fill());
        var layers = ui.section(Component.translatable("citymustgrow.map.layers"),
                check(ui, "terrain", () -> settings.terrain, on -> settings.terrain = on),
                check(ui, "villages", () -> settings.villages, on -> settings.villages = on),
                check(ui, "realms", () -> settings.realms, on -> settings.realms = on),
                check(ui, "roads", () -> settings.roads, on -> settings.roads = on),
                check(ui, "trade", () -> settings.trade, on -> settings.trade = on),
                check(ui, "players", () -> settings.players, on -> settings.players = on),
                check(ui, "waypoints", () -> settings.waypoints, on -> settings.waypoints = on),
                check(ui, "bed_and_death", () -> settings.bedAndDeath, on -> settings.bedAndDeath = on),
                check(ui, "route", () -> settings.route, on -> settings.route = on));
        var minimap = ui.section(Component.translatable("citymustgrow.map.minimap"),
                check(ui, "minimap", () -> settings.minimap, on -> settings.minimap = on),
                check(ui, "rotate", () -> settings.rotate, on -> settings.rotate = on),
                check(ui, "coordinates", () -> settings.coordinates, on -> settings.coordinates = on),
                ui.row(ui.button(Component.translatable("citymustgrow.map.size"), () -> {
                            settings.size = (settings.size + 1) % MapSettings.SIZES.length;
                            maps.saveSettings();
                        }).width(Sizing.fill()),
                        ui.button(Component.literal("+"), () -> zoomMinimap(1.5)).width(Sizing.fixed(16)),
                        ui.button(Component.literal("-"), () -> zoomMinimap(1 / 1.5)).width(Sizing.fixed(16))));
        var march = ui.section(Component.translatable("citymustgrow.map.march_title"),
                ui.text(this::marchLine, Tone.INK).width(Sizing.fill()),
                ui.row(ui.button(Component.translatable("citymustgrow.map.here"), () -> {
                            if (player != null) {
                                map.centre(player.getX(), player.getZ());
                            }
                        }).width(Sizing.fill()),
                        ui.button(Component.translatable("citymustgrow.map.stop"), () -> maps.state().stop()).width(Sizing.fill())));
        var help = ui.muted(Component.translatable("citymustgrow.map.help")).width(Sizing.fill());
        var sidebar = ui.column(layers, minimap, march, ui.spacer(), help).width(Sizing.fixed(SIDEBAR)).height(Sizing.fill());
        return ui.window(ui.header(title), ui.row(map, sidebar).grow(),
                ui.footer(ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    private Widget check(Ui ui, String layer, Supplier<Boolean> on, Consumer<Boolean> set) {
        return ui.check(Component.translatable("citymustgrow.map.layer." + layer), on::get, value -> {
            set.accept(value);
            maps.saveSettings();
        });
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
