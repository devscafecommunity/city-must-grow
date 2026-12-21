package com.devscafe.citymustgrow.client.formation;

import com.devscafe.citymustgrow.protocol.FormationCommand;
import com.devscafe.citymustgrow.protocol.FormationState;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

/**
 * The formations on the client (decision formacoes §4): the menu, the standing orders the server last
 * told, and the keys. Runs at the START of each client tick, before vanilla reads its keys: while the
 * menu is open the number keys pick its lines and never reach the hotbar, so the player keeps moving
 * and fighting with the menu open, as in Mount &amp; Blade.
 */
public final class ClientFormations {

    private final OrderMenu menu = new OrderMenu();
    private final FormationHud hud = new FormationHud(menu, this::state);
    private final Consumer<FormationCommand> send;
    private volatile FormationState state = FormationState.NONE;

    public ClientFormations(Consumer<FormationCommand> send) {
        this.send = send;
    }

    public OrderMenu menu() {
        return menu;
    }

    public FormationHud hud() {
        return hud;
    }

    public FormationState state() {
        return state;
    }

    public void onState(FormationState received) {
        state = received;
    }

    public void onDisconnect() {
        state = FormationState.NONE;
        menu.close();
    }

    /** Before vanilla reads its keys, each client tick. */
    public void beforeTick(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.screen != null) {
            menu.close();
            while (FormationKeys.MENU.consumeClick()) {
                // A key pressed behind a screen is not an order.
            }
            return;
        }
        while (FormationKeys.MENU.consumeClick()) {
            menu.key();
        }
        if (!menu.open()) {
            return;
        }
        var slots = minecraft.options.keyHotbarSlots;
        for (int i = 0; i < slots.length; i++) {
            while (slots[i].consumeClick()) {
                menu.press(i + 1).ifPresent(send);
            }
        }
        menu.tick();
    }
}
