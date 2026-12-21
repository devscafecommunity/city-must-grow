package com.devscafe.citymustgrow.client.forge;

import com.devscafe.citymustgrow.protocol.ArmourersBenchMenu;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitContainerScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * The armourer's bench's screen, in the UI kit's theme: the four part slots down the left, the
 * weapon they make on the right, and between them what it comes to (damage, speed, reach, mass,
 * length, balance, uses) or, when the parts are refused, why. Everything shown comes from the
 * menu's synced data; the screen decides nothing.
 */
public final class ArmourersBenchScreen extends KitContainerScreen<ArmourersBenchMenu> {

    private static final int TEXT_X = 34;
    private static final int TEXT_WIDTH = 108;
    private static final int LINE = 10;
    private static final int LINES = 8;
    private static final int BUTTON = 14;

    public ArmourersBenchScreen(ArmourersBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = ArmourersBenchMenu.INVENTORY_Y + 82;
        this.inventoryLabelY = ArmourersBenchMenu.INVENTORY_Y - 11;
    }

    @Override
    protected List<Region> regions(Ui ui) {
        var regions = new ArrayList<Region>();
        for (int line = 0; line < LINES; line++) {
            int index = line;
            var text = ui.text(() -> line(index), Tone.INK);
            regions.add(new Region(new Rect(TEXT_X, ArmourersBenchMenu.PARTS_Y + line * LINE, TEXT_WIDTH, LINE), text));
        }
        regions.add(new Region(new Rect(ArmourersBenchMenu.RESULT_X + 1, ArmourersBenchMenu.RESULT_Y + 22, BUTTON, BUTTON),
                ui.button(Component.literal(">"), this::nextFamily)
                        .enabled(() -> menu.data(ArmourersBenchMenu.FAMILIES) > 1)));
        return regions;
    }

    /** The words of each line between the parts and the weapon. */
    private Component line(int index) {
        return lines(menu).size() > index ? lines(menu).get(index) : Component.empty();
    }

    /** What the screen says of the menu's state: the weapon's numbers, the reasons it is refused, or what to do. */
    public static List<Component> lines(ArmourersBenchMenu menu) {
        var lines = new ArrayList<Component>();
        if (menu.data(ArmourersBenchMenu.REFUSALS) != 0) {
            lines.add(Component.translatable("citymustgrow.forge.bench.refused"));
            for (int reason = 0; reason < ArmourersBenchMenu.REASONS.size(); reason++) {
                if (menu.refused(reason)) {
                    lines.add(Component.translatable("citymustgrow.forge.refusal." + ArmourersBenchMenu.REASONS.get(reason)));
                }
            }
            return lines;
        }
        if (menu.data(ArmourersBenchMenu.DURABILITY) == 0) {
            lines.add(Component.translatable(menu.hasParts() ? "citymustgrow.forge.bench.incomplete" : "citymustgrow.forge.bench.empty"));
            lines.add(Component.translatable("citymustgrow.forge.bench.slots"));
            return lines;
        }
        lines.add(Component.translatable("citymustgrow.forge.bench.damage", fixed(menu.data(ArmourersBenchMenu.DAMAGE_X10), 10, 1)));
        lines.add(Component.translatable("citymustgrow.forge.bench.speed", fixed(menu.data(ArmourersBenchMenu.SPEED_X100), 100, 2)));
        lines.add(Component.translatable("citymustgrow.forge.bench.reach", fixed(menu.data(ArmourersBenchMenu.REACH_X100), 100, 2)));
        lines.add(Component.translatable("citymustgrow.forge.bench.mass", fixed(menu.data(ArmourersBenchMenu.MASS_DAG), 100, 2)));
        lines.add(Component.translatable("citymustgrow.forge.bench.length", menu.data(ArmourersBenchMenu.LENGTH_CM)));
        lines.add(Component.translatable("citymustgrow.forge.bench.balance", fixed(menu.data(ArmourersBenchMenu.BALANCE_X10), 10, 1)));
        lines.add(Component.translatable("citymustgrow.forge.bench.durability", menu.data(ArmourersBenchMenu.DURABILITY)));
        return lines;
    }

    private static String fixed(int value, int scale, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f", value / (double) scale);
    }

    private void nextFamily() {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ArmourersBenchMenu.NEXT_FAMILY);
        }
    }
}
