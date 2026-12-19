package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.census.CensusScreen;
import com.devscafe.citymustgrow.client.defense.GarrisonScreen;
import com.devscafe.citymustgrow.client.villager.VillagerScreen;
import com.devscafe.citymustgrow.protocol.ActorView;
import com.devscafe.citymustgrow.protocol.CensusPanel;
import com.devscafe.citymustgrow.protocol.Face;
import com.devscafe.citymustgrow.protocol.GarrisonPanel;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.ui.widget.Figure;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.ScrollList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * Our people whole, in 3D, as Mount &amp; Blade shows its troops (decision ui-kit §figuras): on the
 * villager card, by the census and by the garrison, with their arms and armor, a knight on his
 * armored warhorse; those far away from what the server told, one near as the very body he is, on
 * the very horse he rides, his own warhorse that came with his troop. Rows are picked and figures turned with the real mouse. Screenshots in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class PeopleInThreeD {

    private static final MarketOffer.Anchor ANYWHERE = new MarketOffer.Anchor(0, 0, 0, 1_000_000);
    private static final Gear KNIGHT = new Gear(List.of("minecraft:diamond_sword", "minecraft:shield", "minecraft:iron_helmet",
            "minecraft:iron_chestplate", "minecraft:iron_leggings", "minecraft:iron_boots"), Gear.UNDYED,
            new Gear.Mount("minecraft:horse", "minecraft:iron_horse_armor"));
    private static final Gear OUTRIDER = new Gear(List.of("minecraft:iron_sword", "", "minecraft:chainmail_helmet",
            "minecraft:leather_chestplate", "minecraft:leather_leggings", "minecraft:leather_boots"), 0xD8B040,
            new Gear.Mount("minecraft:horse", "minecraft:leather_horse_armor"));
    private static final Gear SPEARMAN = new Gear(List.of("minecraft:iron_spear", "minecraft:shield", "minecraft:leather_helmet",
            "minecraft:chainmail_chestplate", "minecraft:leather_leggings", "minecraft:leather_boots"), 0xD8B040, Gear.Mount.NONE);
    private static final Gear FARMER = new Gear(List.of("minecraft:iron_hoe"), Gear.UNDYED, Gear.Mount.NONE);
    private static final Face KNIGHT_FACE = new Face("troop/plains/knight", new UUID(11, 3), ActorView.Sex.MAN);
    private static final Face OUTRIDER_FACE = new Face("troop/plains/outrider", new UUID(12, 5), ActorView.Sex.WOMAN);
    private static final Face SPEARMAN_FACE = new Face("troop/plains/spearman", new UUID(13, 7), ActorView.Sex.MAN);
    private static final Face FARMER_FACE = new Face("farmer", new UUID(5, 9), ActorView.Sex.WOMAN);
    private static final int TIMEOUT_TICKS = 100;

    private PeopleInThreeD() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        aFarmerOnHerCard(context);
        aKnightOnHisCardOnHisHorse(context);
        theCensusShowsWhoIsPicked(context);
        theGarrisonShowsItsSoldiersArmedAndMounted(context);
        aKnightNearOnTheHorseHeRides(context, server);
    }

    /** One far away: a body of the client's own, in her outfit, her hoe in hand. */
    private static void aFarmerOnHerCard(ClientGameTestContext context) {
        open(context, card("Violante Reis", "minecraft:farmer", false, FARMER_FACE, FARMER));
        assertShowing(context, "the farmer's card");
        context.takeScreenshot("figure_card_farmer");
        context.setScreen(() -> null);
    }

    /** The knight, sword and shield, on his warhorse in iron; then turned round by dragging him. */
    private static void aKnightOnHisCardOnHisHorse(ClientGameTestContext context) {
        open(context, card("Duarte Pereira", "citymustgrow:troop/plains/knight", true, KNIGHT_FACE, KNIGHT));
        assertShowing(context, "the knight's card");
        assertMounted(context, -1, KNIGHT_FACE, KNIGHT, "minecraft:iron_horse_armor", "the knight far away");
        context.takeScreenshot("figure_card_knight_mounted");
        float before = context.computeOnClient(client -> figure(client).yaw());
        drag(context, 24);
        float after = context.computeOnClient(client -> figure(client).yaw());
        context.takeScreenshot("figure_card_knight_turned");
        if (Math.abs(wrap(after - before)) < 20) {
            throw new AssertionError("dragging the knight should turn him round: " + before + " -> " + after);
        }
        context.setScreen(() -> null);
    }

    /** The census: the first shown on the stage, then the knight picked by a click on his row. */
    private static void theCensusShowsWhoIsPicked(ClientGameTestContext context) {
        var people = List.of(
                new CensusPanel.Person(-1, "Ana Reis", "minecraft:farmer", false, 2, false, "", false, 100, FARMER_FACE)
                        .withGear(FARMER),
                new CensusPanel.Person(-1, "Brás Lopes", "citymustgrow:troop/plains/spearman", true, 0, false, "", false, 100,
                        SPEARMAN_FACE).withGear(SPEARMAN),
                new CensusPanel.Person(-1, "Duarte Pereira", "citymustgrow:troop/plains/knight", true, 0, false, "", false, 100,
                        KNIGHT_FACE).withGear(KNIGHT));
        var panel = new CensusPanel("Pedra Alta", 6, 12, 3, 1, people, ANYWHERE);
        context.setScreen(() -> new CensusScreen(panel, entity -> { }));
        context.waitTicks(5);
        assertShowing(context, "the census");
        context.takeScreenshot("figure_census_first");
        clickRow(context, 2);
        var on = context.computeOnClient(client -> ((CensusScreen) client.screen).onStage().map(CensusPanel.Person::name).orElse(""));
        if (!on.equals("Duarte Pereira")) {
            throw new AssertionError("a click on the knight's row should put him on the stage, it shows " + on);
        }
        context.takeScreenshot("figure_census_knight");
        context.setScreen(() -> null);
    }

    /** The garrison: the knight mounted in iron, the outrider on a horse in leather, the spearman on foot. */
    private static void theGarrisonShowsItsSoldiersArmedAndMounted(ClientGameTestContext context) {
        var guards = List.of(
                new GarrisonPanel.Guard(-1, "Brás Lopes", "citymustgrow:troop/plains/spearman", false, "post", "minecraft:iron_spear",
                        9, 100, 3, 40, 150, List.of("citymustgrow:troop/plains/pikeman"), "", SPEARMAN_FACE, SPEARMAN),
                new GarrisonPanel.Guard(-1, "Duarte Pereira", "citymustgrow:troop/plains/knight", false, "round",
                        "minecraft:diamond_sword", 20, 100, 6, 0, 0, List.of(), "", KNIGHT_FACE, KNIGHT),
                new GarrisonPanel.Guard(-1, "Inês Lopes", "citymustgrow:troop/plains/outrider", false, "intercept",
                        "minecraft:iron_sword", 7, 70, 4, 0, 0, List.of(), "", OUTRIDER_FACE, OUTRIDER));
        var panel = new GarrisonPanel("Pedra Alta", 4, 12, false, guards, 1, List.of(), new VillageBook.Lately(0, 0, 0, 0), ANYWHERE);
        context.setScreen(() -> new GarrisonScreen(panel, entity -> { }));
        context.waitTicks(5);
        assertShowing(context, "the garrison");
        context.takeScreenshot("figure_garrison_spearman");
        clickRow(context, 1);
        var on = context.computeOnClient(client -> ((GarrisonScreen) client.screen).onStage().map(GarrisonPanel.Guard::name).orElse(""));
        if (!on.equals("Duarte Pereira")) {
            throw new AssertionError("a click on the knight's row should put him on the stage, it shows " + on);
        }
        context.waitTicks(2);
        context.takeScreenshot("figure_garrison_knight_mounted");
        clickRow(context, 2);
        context.waitTicks(2);
        context.takeScreenshot("figure_garrison_outrider_mounted");
        context.setScreen(() -> null);
    }

    /**
     * A knight in the world comes with his own warhorse and rides it (decision arvores-de-tropas §11):
     * seen in the world on his horse in iron, then on his card, which shows the very body and the very
     * horse he rides (what he holds and wears now), not what the server would dress one far away in.
     */
    private static void aKnightNearOnTheHorseHeRides(ClientGameTestContext context, TestDedicatedServerContext server) {
        // Out on the open flat, away from the village the earlier steps left the player in.
        server.runCommand("tp @a 400 -60 400 0 10");
        context.waitTicks(60);
        server.runCommand("execute as @a at @s positioned ~ ~ ~6 run citymustgrow debug actor citymustgrow:troop/plains/knight");
        context.waitFor(client -> rider(client) >= 0, TIMEOUT_TICKS);
        // Held still for the picture: the knight and his horse with no mind of their own for now.
        server.runCommand("execute as @e[type=citymustgrow:actor] run data merge entity @s {NoAI:1b}");
        server.runCommand("execute as @e[type=minecraft:horse] run data merge entity @s {NoAI:1b}");
        context.waitTicks(10);
        int entity = context.computeOnClient(PeopleInThreeD::rider);
        // From his side, six blocks off, as the horse's body is turned: the horse under him whole.
        String side = context.computeOnClient(client -> {
            var horse = (net.minecraft.world.entity.LivingEntity) client.level.getEntity(entity).getVehicle();
            double across = Math.toRadians(horse.yBodyRot);
            return String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f", horse.getX() + 6 * Math.cos(across), horse.getY(),
                    horse.getZ() + 6 * Math.sin(across));
        });
        server.runCommand("tp @a " + side);
        server.runCommand("execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing entity "
                + "@e[type=minecraft:horse,sort=nearest,limit=1] feet");
        context.waitTicks(20);
        context.getInput().setCursorPos(0, 0);
        context.takeScreenshot("knight_riding_in_the_world");
        var who = context.computeOnClient(client -> client.level.getEntity(entity).getUUID());
        String horse = context.computeOnClient(client -> {
            var vehicle = client.level.getEntity(entity).getVehicle();
            return vehicle instanceof net.minecraft.world.entity.animal.equine.AbstractHorse ridden
                    ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(
                            ridden.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY).getItem()).toString()
                    : "no horse: " + vehicle;
        });
        if (!horse.equals("minecraft:iron_horse_armor")) {
            throw new AssertionError("the knight should ride his own warhorse in iron, he rides " + horse);
        }
        open(context, card(entity, "Duarte Pereira", "citymustgrow:troop/plains/knight", true,
                new Face("troop/plains/knight", who, ActorView.Sex.MAN), Gear.NONE));
        assertShowing(context, "the card of a knight riding near");
        assertMounted(context, entity, new Face("troop/plains/knight", who, ActorView.Sex.MAN), Gear.NONE,
                "minecraft:iron_horse_armor", "the knight riding near");
        context.takeScreenshot("figure_card_knight_riding_near");
        context.setScreen(() -> null);
        server.runCommand("kill @e[type=citymustgrow:actor]");
        server.runCommand("kill @e[type=minecraft:horse]");
    }

    /** The client id of an actor riding something, {@code -1} for none yet. */
    private static int rider(Minecraft client) {
        for (var entity : client.level.entitiesForRendering()) {
            if (entity.isPassenger() && !(entity instanceof net.minecraft.world.entity.player.Player)) {
                return entity.getId();
            }
        }
        return -1;
    }

    private static VillagerCard card(String name, String profession, boolean serving, Face face, Gear gear) {
        return card(-1, name, profession, serving, face, gear);
    }

    private static VillagerCard card(int entity, String name, String profession, boolean serving, Face face, Gear gear) {
        return new VillagerCard(entity, name, "Pedra Alta", profession, serving ? 0 : 3, false, serving, "", "", List.of(), 0,
                serving ? "serve" : "work", true, false, ANYWHERE, true, 17, "friendly", false, "cheerful", List.of(), face)
                .withGear(gear);
    }

    private static void open(ClientGameTestContext context, VillagerCard card) {
        context.setScreen(() -> new VillagerScreen(card, payload -> { }));
        context.waitTicks(5);
    }

    private static void assertShowing(ClientGameTestContext context, String where) {
        if (!context.computeOnClient(client -> figure(client).showing())) {
            throw new AssertionError(where + " should show someone whole on its stage");
        }
    }

    /**
     * The figure of someone is the rider on the beast in one picture: its body's state carries the
     * horse, in {@code armor}, and a seat above its hooves; the rider sits as a passenger.
     */
    private static void assertMounted(ClientGameTestContext context, int entity, Face face, Gear gear, String armor, String who) {
        String found = context.computeOnClient(client -> com.devscafe.citymustgrow.client.figure.Figures.of(entity, face, gear)
                .map(model -> {
                    if (!(model.state() instanceof com.devscafe.citymustgrow.client.actor.ActorRenderState rider)) {
                        return "not one of the people: " + model.state();
                    }
                    if (!(rider.mount instanceof net.minecraft.client.renderer.entity.state.EquineRenderState horse)) {
                        return "on no horse: " + rider.mount;
                    }
                    var worn = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(horse.bodyArmorItem.getItem()).toString();
                    return worn.equals(armor) && rider.isPassenger && rider.seat > 0.5f && rider.seat < 1.5f
                            && model.height() > rider.seat + 1.5f ? "" : "horse in " + worn + ", seat " + rider.seat
                            + ", passenger " + rider.isPassenger + ", height " + model.height();
                }).orElse("no figure"));
        if (!found.isEmpty()) {
            throw new AssertionError(who + " should be drawn on his horse in " + armor + ": " + found);
        }
    }

    private static Figure figure(Minecraft client) {
        return ((KitScreen) client.screen).root().all().stream().filter(Figure.class::isInstance).map(Figure.class::cast)
                .findFirst().orElseThrow(() -> new AssertionError("the screen should have a stage"));
    }

    /** Drags the figure {@code pixels} GUI pixels to the right with the real mouse. */
    private static void drag(ClientGameTestContext context, int pixels) {
        double[] at = context.computeOnClient(client -> {
            var box = figure(client).bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale, scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(1);
        for (int step = 0; step < 4; step++) {
            context.getInput().moveCursor(pixels * at[2] / 4, 0);
            context.waitTicks(1);
        }
        context.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }

    /** Clicks the {@code index}th row of the open screen's list with the real mouse. */
    private static void clickRow(ClientGameTestContext context, int index) {
        double[] at = context.computeOnClient(client -> {
            var list = ((KitScreen) client.screen).root().all().stream().filter(ScrollList.class::isInstance)
                    .map(ScrollList.class::cast).findFirst().orElseThrow();
            var box = list.bounds().inset(list.padding());
            int rowHeight = list.rowHeight().getAsInt();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 3.0) * scale, (box.y() + rowHeight * index + rowHeight / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(2);
    }

    private static float wrap(float degrees) {
        float wrapped = degrees % 360;
        return wrapped > 180 ? wrapped - 360 : wrapped <= -180 ? wrapped + 360 : wrapped;
    }
}
