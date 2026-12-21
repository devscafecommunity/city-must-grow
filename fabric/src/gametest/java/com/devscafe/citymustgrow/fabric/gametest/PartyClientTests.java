package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.client.party.CompanionGearScreen;
import com.devscafe.citymustgrow.client.party.PartyNotes;
import com.devscafe.citymustgrow.client.party.PartyScreen;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.party.Caravan;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.party.Party;
import com.devscafe.citymustgrow.core.party.Stance;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.protocol.CompanionGearMenu;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Items;

/**
 * The caravan master as the player sees it (decision mestre-da-caravana), in Portuguese: the item
 * used opens the party (a companion's card, a mercenary's promotion), a point spent with the mouse,
 * a companion's gear opened from its button and a sword given through the menu's own click packet,
 * back to the party when it closes, and the prisoners, one ransomed at a tavern keeper with the
 * mouse. Screenshots in {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class PartyClientTests {

    private static final int TIMEOUT_TICKS = 200;
    private static final ResourceId MILITIA = ResourceId.parse("citymustgrow:troop/plains/militia");
    private static final ResourceId FOOTMAN = ResourceId.parse("citymustgrow:troop/plains/footman");

    private PartyClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("time set noon");
        // Looking at the sky: a use on something in front would open that instead.
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 -90");
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            long today = Taverns.today(level);
            var mod = CityMustGrow.running().orElseThrow();
            player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 12_000, 4));
            var osk = mod.taverns().companions().get("osk").orElseThrow();
            Taverns.data(level).put(player.getUUID(), Retinue.NONE.recruit(osk, today).hire(MILITIA, 2, 1, today).hire(FOOTMAN, 1, 2, today));
            var party = Party.NONE.gain("osk", 70).gain("m0", 85).gain("m1", 30).order("m2", Stance.STASHED)
                    .capture(ResourceId.parse("citymustgrow:bandit/looter"), 1, today - 2)
                    .capture(ResourceId.parse("citymustgrow:bandit/forest_bandit"), 2, today - 1)
                    .capture(ResourceId.parse("citymustgrow:bandit/mountain_bandit"), 3, today);
            Caravan.data(level).put(player.getUUID(), party);
            // Four levels of Leadership: room for six, so a prisoner may be asked to join.
            var led = new java.util.EnumMap<com.devscafe.citymustgrow.core.progression.Skill, Long>(
                    com.devscafe.citymustgrow.core.progression.Skill.class);
            led.put(com.devscafe.citymustgrow.core.progression.Skill.LEADERSHIP,
                    com.devscafe.citymustgrow.core.progression.XpCurve.threshold(4) * 100);
            com.devscafe.citymustgrow.common.sheet.Sheets.data(level).put(player.getUUID(),
                    new com.devscafe.citymustgrow.core.progression.Sheet(led, java.util.List.of(), java.util.Map.of()));
            mod.taverns().follow(player);
        });
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:caravan_master");
        server.runCommand("give @a minecraft:emerald 20");
        server.runCommand("give @a minecraft:diamond_sword");
        context.waitTicks(20);
        try {
            language(context, "pt_pt");
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(client -> client.screen instanceof PartyScreen, TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(10);
            shot(context, "party_companion_card");

            // A point spent on Combat with the mouse: the server's answer shows it spent.
            String combat = context.computeOnClient(client -> Component.translatable("citymustgrow.sheet.skill.combat").getString());
            click(context, button -> button.isEnabled() && button.label().getString().startsWith(combat));
            context.waitFor(client -> client.screen instanceof PartyScreen screen && screen.view().member("osk")
                    .map(osk -> osk.points() == 0).orElse(false), TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            shot(context, "party_companion_point_spent");

            context.runOnClient(client -> ((PartyScreen) client.screen).pick("m0"));
            context.waitTicks(3);
            shot(context, "party_mercenary_promotion");

            // Donating m0 to the garrison of the village founded right here (decision guarnicao-doacao-de-tropas):
            // free, a first click arms the button, a second confirms it.
            server.runCommand("execute as @a at @s run citymustgrow debug found Doacao Teste");
            context.waitTicks(5);
            context.runOnClient(client -> PartyNotes.reopen());
            context.waitFor(client -> client.screen instanceof PartyScreen screen && screen.view().canDonate(), TIMEOUT_TICKS);
            int donated = server.computeOnServer(minecraft -> CityMustGrow.running().orElseThrow().taverns().bodies()
                    .body(minecraft.getPlayerList().getPlayers().getFirst().getUUID(), "m0").map(Actor::getId).orElse(-1));
            String donate = Component.translatable("citymustgrow.party.donate", "Doacao Teste").getString();
            String confirmDonate = Component.translatable("citymustgrow.party.donate.confirm", "Doacao Teste").getString();
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            shot(context, "party_donate_button");
            click(context, button -> button.label().getString().equals(donate));
            context.waitFor(client -> client.screen instanceof PartyScreen screen && screen.root().all().stream()
                    .filter(Button.class::isInstance).map(Button.class::cast)
                    .anyMatch(button -> button.label().getString().equals(confirmDonate)), TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            shot(context, "party_donate_confirm");
            click(context, button -> button.label().getString().equals(confirmDonate));
            context.waitFor(client -> client.screen instanceof PartyScreen screen && screen.view().member("m0").isEmpty(), TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            shot(context, "party_donated");
            boolean joinedGarrison = server.computeOnServer(minecraft -> {
                var level = minecraft.overworld();
                var village = level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.persistence.VillagesSavedData.TYPE)
                        .all().stream().filter(found -> found.name().equals("Doacao Teste")).findFirst().orElseThrow();
                return level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.defense.DefenseSavedData.TYPE)
                        .hired(village.id()).stream().anyMatch(id -> level.getEntity(id) != null
                                && level.getEntity(id).getId() == donated);
            });
            if (!joinedGarrison) {
                throw new AssertionError("the donated mercenary should join the found village's garrison");
            }

            context.runOnClient(client -> ((PartyScreen) client.screen).pick("m2"));
            context.waitTicks(3);
            shot(context, "party_stashed");

            // The companion's gear, from its button.
            context.runOnClient(client -> ((PartyScreen) client.screen).pick("osk"));
            context.waitTicks(2);
            click(context, button -> button.label().getString().equals(Component.translatable("citymustgrow.party.gear").getString()));
            context.waitFor(client -> client.screen instanceof CompanionGearScreen, TIMEOUT_TICKS);
            // The sword given as a shift-click gives it: the menu's own click packet, the server deciding.
            context.runOnClient(client -> {
                var menu = (CompanionGearMenu) client.player.containerMenu;
                int sword = -1;
                for (int i = CompanionGearMenu.SIZE; i < menu.slots.size(); i++) {
                    if (menu.getSlot(i).getItem().is(Items.DIAMOND_SWORD)) {
                        sword = i;
                    }
                }
                client.gameMode.handleInventoryMouseClick(menu.containerId, sword, 0, ClickType.QUICK_MOVE, client.player);
            });
            context.waitFor(client -> client.player.containerMenu instanceof CompanionGearMenu menu && menu.worn(0).is(Items.DIAMOND_SWORD),
                    TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(15);
            shot(context, "party_companion_gear");
            boolean worn = server.computeOnServer(minecraft -> {
                var player = minecraft.getPlayerList().getPlayers().getFirst();
                return CityMustGrow.running().orElseThrow().taverns().bodies().body(player.getUUID(), "osk")
                        .map(body -> body.getMainHandItem().is(Items.DIAMOND_SWORD)).orElse(false);
            });
            if (!worn) {
                throw new AssertionError("the companion's body should hold the sword given through the menu");
            }
            // Closing the menu goes back to the party.
            context.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
            context.waitFor(client -> client.screen instanceof PartyScreen, TIMEOUT_TICKS);

            // The prisoners, with a tavern keeper by to pay a ransom.
            server.runCommand("execute as @a at @s positioned ~3 ~ ~ run citymustgrow debug actor citymustgrow:tavern_keeper");
            context.waitTicks(5);
            context.runOnClient(client -> {
                ((PartyScreen) client.screen).show(PartyScreen.Tab.PRISONERS);
                PartyNotes.reopen();
            });
            context.waitFor(client -> client.screen instanceof PartyScreen screen && screen.view().ransomHere(), TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(10);
            shot(context, "party_prisoners");
            click(context, button -> button.label().getString().startsWith(Component.translatable("citymustgrow.party.prisoner.ransom", 0)
                    .getString().substring(0, 4)));
            context.waitFor(client -> client.screen instanceof PartyScreen screen && screen.view().prisoners().size() == 2, TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            shot(context, "party_prisoner_ransomed");
        } finally {
            context.setScreen(() -> null);
            language(context, "en_us");
            server.runOnServer(minecraft -> {
                var player = minecraft.getPlayerList().getPlayers().getFirst();
                var level = player.level();
                var mod = CityMustGrow.running().orElseThrow();
                Taverns.data(level).put(player.getUUID(), Retinue.NONE);
                Caravan.data(level).put(player.getUUID(), Party.NONE);
                Caravan.data(level).gear(player.getUUID(), "osk", java.util.List.of());
                mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
                level.getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(16),
                        actor -> actor.persona().filter(Taverns.KEEPER::equals).isPresent()).forEach(Actor::discard);
                // The village founded for the donation, and the mercenary it left to serve it.
                var villages = level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.persistence.VillagesSavedData.TYPE);
                villages.all().stream().filter(found -> found.name().equals("Doacao Teste")).findFirst().ifPresent(village -> {
                    level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.defense.DefenseSavedData.TYPE)
                            .hired(village.id()).forEach(id -> {
                                var entity = level.getEntity(id);
                                if (entity != null) {
                                    entity.discard();
                                }
                            });
                    villages.remove(village.id());
                });
            });
            server.runCommand("clear @a");
            context.waitTicks(5);
        }
    }

    /** A screenshot with no toast over the window (the chat's warning, new recipes). */
    private static void shot(ClientGameTestContext context, String name) {
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTicks(2);
        context.takeScreenshot(name);
    }

    /** The client in {@code code}, its resources reloaded. */
    private static void language(ClientGameTestContext context, String code) {
        context.runOnClient(client -> {
            client.getLanguageManager().setSelected(code);
            client.options.languageCode = code;
            client.reloadResourcePacks();
        });
        context.waitFor(client -> client.getOverlay() == null, 2 * TIMEOUT_TICKS);
        context.waitTicks(5);
    }

    /** Clicks the first button of the open kit screen that {@code which} picks, with the mouse. */
    private static void click(ClientGameTestContext context, Predicate<Button> which) {
        double[] at = context.computeOnClient(client -> {
            var button = ((KitScreen) client.screen).root().all().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(which).findFirst().orElseThrow(() -> new AssertionError("no such button on " + client.screen));
            var box = button.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }
}
