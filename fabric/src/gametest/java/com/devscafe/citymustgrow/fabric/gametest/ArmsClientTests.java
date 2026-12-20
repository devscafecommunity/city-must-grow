package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.arms.ArmsTab;
import com.devscafe.citymustgrow.client.sheet.SheetScreen;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.arms.Armouries;
import com.devscafe.citymustgrow.core.arms.Arms;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.protocol.SheetAct;
import java.util.EnumMap;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.CameraType;

/**
 * The weapons in the real client (decision armas-e-maos §7): the identity tag opens the sheet and
 * its «Armas» tab shows the proficiencies the server sent, the hands and the stance; holding other
 * weapons and opening it again shows them encumbered. Then the weapons in hand in the first and
 * third person. Screenshots in {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class ArmsClientTests {

    private static final int TIMEOUT = 200;

    private ArmsClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().forEach(player -> {
            var xp = new EnumMap<Proficiency, Long>(Proficiency.class);
            int[] levels = {12, 3, 6, 5, 8, 0, 2};
            var all = Proficiency.values();
            for (int i = 0; i < all.length; i++) {
                xp.put(all[i], (XpCurve.threshold(levels[i]) + 90L * i) * 100);
            }
            Armouries.data(player.level()).put(player.getUUID(), new Arms(xp));
        }));
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:identity_tag");
        server.runCommand("item replace entity @a weapon.offhand with citymustgrow:dagger");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 -90");
        context.waitTicks(5);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof SheetScreen, TIMEOUT);
        // With the sheet open, the hands take a sword and a dagger and the server sends the sheet again.
        resend(context, server, "citymustgrow:arming_sword", "citymustgrow:dagger");
        context.waitFor(client -> ArmsTab.latest().hands().offHandStrike(), TIMEOUT);
        context.runOnClient(client -> {
            var screen = (SheetScreen) client.screen;
            screen.show(SheetScreen.Tab.ARMS);
            screen.pickProficiency(0);
        });
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot("arms_tab_two_swords");
        if (ArmsTab.latest().lines().size() != Proficiency.values().length || ArmsTab.latest().lines().getFirst().level() != 12) {
            throw new AssertionError("the tab should show the seven proficiencies the server sent: " + ArmsTab.latest());
        }
        resend(context, server, "citymustgrow:longsword", "citymustgrow:heater_shield");
        context.waitFor(client -> ArmsTab.latest().hands().encumbered(), TIMEOUT);
        context.runOnClient(client -> ((SheetScreen) client.screen).pickProficiency(1));
        context.waitTicks(3);
        context.takeScreenshot("arms_tab_encumbered");
        resend(context, server, "citymustgrow:arming_sword", "citymustgrow:kite_shield");
        context.waitFor(client -> ArmsTab.latest().hands().shieldBlocks(), TIMEOUT);
        context.runOnClient(client -> ((SheetScreen) client.screen).pickProficiency(3));
        context.waitTicks(3);
        context.takeScreenshot("arms_tab_sword_and_shield");
        context.setScreen(() -> null);

        // Facing the open field to the south for the first person, the chat cleared so nothing covers the hands.
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 10");
        hold(context, server, "citymustgrow:arming_sword", "citymustgrow:dagger");
        context.takeScreenshot("arms_first_person_two_swords");
        hold(context, server, "citymustgrow:longsword", "air");
        context.takeScreenshot("arms_first_person_longsword");
        hold(context, server, "citymustgrow:arming_sword", "citymustgrow:heater_shield");
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(15);
        context.takeScreenshot("arms_first_person_blocking");
        context.getInput().releaseKey(options -> options.keyUse);
        // The weapons side on, on armor stands in a row before the player.
        hold(context, server, "air", "air");
        stand(server, -3, "citymustgrow:pike", "air");
        stand(server, -1.5, "citymustgrow:halberd", "air");
        stand(server, 0, "citymustgrow:longsword", "air");
        stand(server, 1.5, "citymustgrow:war_hammer", "air");
        stand(server, 3, "citymustgrow:flanged_mace", "citymustgrow:kite_shield");
        context.waitTicks(20);
        context.takeScreenshot("arms_on_armor_stands_long");
        server.runCommand("kill @e[type=armor_stand]");
        stand(server, -3, "citymustgrow:dagger", "citymustgrow:round_shield");
        stand(server, -1.5, "citymustgrow:short_sword", "citymustgrow:heater_shield");
        stand(server, 0, "citymustgrow:arming_sword", "citymustgrow:dagger");
        stand(server, 1.5, "citymustgrow:longbow", "air");
        stand(server, 3, "citymustgrow:javelin", "citymustgrow:tower_shield");
        context.waitTicks(20);
        context.takeScreenshot("arms_on_armor_stands_short");
        server.runCommand("kill @e[type=armor_stand]");
        // Out in the open field, facing south: the front camera looks back north at the player.
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~8 0 0");
        context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        hold(context, server, "citymustgrow:arming_sword", "citymustgrow:tower_shield");
        context.takeScreenshot("arms_third_person_sword_and_tower_shield");
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(15);
        context.takeScreenshot("arms_third_person_blocking");
        context.getInput().releaseKey(options -> options.keyUse);
        hold(context, server, "citymustgrow:pike", "air");
        context.takeScreenshot("arms_third_person_pike");
        hold(context, server, "citymustgrow:war_hammer", "air");
        context.takeScreenshot("arms_third_person_war_hammer");
        hold(context, server, "citymustgrow:short_sword", "citymustgrow:round_shield");
        context.takeScreenshot("arms_third_person_short_sword_and_round_shield");
        hold(context, server, "citymustgrow:longbow", "citymustgrow:javelin");
        context.takeScreenshot("arms_third_person_longbow_and_javelin");
        context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
        hold(context, server, "air", "air");
    }

    /** An armor stand side on, {@code across} blocks to the side and four ahead (south), holding {@code main} and {@code off}. */
    private static void stand(TestDedicatedServerContext server, double across, String main, String off) {
        server.runCommand("execute as @a at @s run summon minecraft:armor_stand ~" + (-across) + " ~ ~4 {ShowArms:1b,NoGravity:1b,"
                + "Invulnerable:1b,Rotation:[90f,0f],equipment:{mainhand:{id:\"" + main + "\",count:1}"
                + ("air".equals(off) ? "" : ",offhand:{id:\"" + off + "\",count:1}") + "}}");
    }

    private static void hold(ClientGameTestContext context, TestDedicatedServerContext server, String main, String off) {
        server.runCommand("item replace entity @a weapon.mainhand with " + main);
        server.runCommand("item replace entity @a weapon.offhand with " + off);
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.waitTicks(20);
    }

    private static void resend(ClientGameTestContext context, TestDedicatedServerContext server, String main, String off) {
        server.runCommand("item replace entity @a weapon.mainhand with " + main);
        server.runCommand("item replace entity @a weapon.offhand with " + off);
        context.waitTicks(3);
        server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers()
                .forEach(player -> CityMustGrow.running().orElseThrow().onSheetAct(player, SheetAct.open())));
    }
}
