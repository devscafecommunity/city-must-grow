package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.governance.GovernScreen;
import com.devscafe.citymustgrow.common.governance.Governance;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.network.chat.Component;

/**
 * The Right to Rule in the real client (decision direito-de-reinar): far from every village the
 * player uses the charter and a village is founded ahead of them, hall, bell and settlers; then,
 * sneaking with the identity tag, the king opens «Governar» and sets the tax with a click, as a
 * player does. Screenshots in {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class ReignClientTests {

    private static final int TIMEOUT = 200;
    /** Far from the other client tests' villages (the founding distance is 160 blocks). */
    private static final int AT = 6_000;

    private ReignClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("time set noon");
        server.runCommand("tp @a " + AT + " -60 " + AT + " -90 -90");
        context.waitTicks(60);
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:right_to_rule");
        context.waitTicks(5);
        context.getInput().pressKey(options -> options.keyUse);
        boolean crowned = false;
        for (int tries = 0; tries < TIMEOUT / 10 && !crowned; tries++) {
            context.waitTicks(10);
            crowned = server.computeOnServer(minecraft -> !Governance.reigns(minecraft.overworld()).isEmpty());
        }
        if (!crowned) {
            throw new AssertionError("the charter should found a realm far from every village");
        }
        boolean spent = server.computeOnServer(minecraft -> minecraft.getPlayerList().getPlayers().stream()
                .noneMatch(player -> player.getMainHandItem().is(com.devscafe.citymustgrow.common.governance.RightToRuleItem.get())));
        if (!spent) {
            throw new AssertionError("the charter should be spent once the realm is founded");
        }
        context.waitTicks(20);
        context.takeScreenshot("realm_founded_message");
        // The hall ahead (east), its door to the king, looked at from back and a little above, the GUI hidden.
        server.runCommand("tp @a " + (AT - 6) + " -56 " + AT + " -90 12");
        context.waitTicks(40);
        context.runOnClient(client -> client.options.hideGui = true);
        context.takeScreenshot("realm_founded_hall");
        context.runOnClient(client -> client.options.hideGui = false);

        server.runCommand("tp @a " + (AT + 2) + " -60 " + AT + " -90 -90");
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:identity_tag");
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.waitTicks(10);
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(2);
        context.getInput().pressKey(options -> options.keyUse);
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitFor(client -> client.screen instanceof GovernScreen, TIMEOUT);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot("govern_screen");
        var panel = context.computeOnClient(client -> ((GovernScreen) client.screen).panel());
        if (panel.population() < 10 || !panel.tax().equals("none")) {
            throw new AssertionError("the king's village should open with its ten settlers and no tax: " + panel);
        }
        // A click on «High», as a player does: the server answers with the panel as it now is.
        double[] high = context.computeOnClient(client -> {
            var button = ((KitScreen) client.screen).root().all().stream()
                    .filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(each -> each.label().getString().equals(Component.translatable("citymustgrow.governance.tax.high").getString()))
                    .findFirst().orElseThrow(() -> new AssertionError("the screen should have a high tax button"));
            var box = button.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(high[0], high[1]);
        context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitFor(client -> client.screen instanceof GovernScreen screen && screen.panel().tax().equals("high"), TIMEOUT);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot("govern_screen_high_tax");
        // In Portuguese, as the user reads it.
        context.runOnClient(client -> {
            client.getLanguageManager().setSelected("pt_pt");
            client.options.languageCode = "pt_pt";
            client.reloadResourcePacks();
        });
        try {
            context.waitFor(client -> client.getOverlay() == null, TIMEOUT * 3);
            context.waitTicks(5);
            context.takeScreenshot("govern_screen_pt");
        } finally {
            context.runOnClient(client -> {
                client.getLanguageManager().setSelected("en_us");
                client.options.languageCode = "en_us";
                client.reloadResourcePacks();
            });
            context.waitFor(client -> client.getOverlay() == null, TIMEOUT * 3);
        }
        context.setScreen(() -> null);
    }
}
