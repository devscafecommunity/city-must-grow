package com.devscafe.citymustgrow.client.party;

import com.devscafe.citymustgrow.client.figure.Figures;
import com.devscafe.citymustgrow.client.figure.Stages;
import com.devscafe.citymustgrow.protocol.CompanionGearMenu;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.PartyView;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.widget.KitContainerScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * A companion's gear (decision mestre-da-caravana §4), in the kit's theme: their armour down the
 * left, their hands by them, and the companion whole in 3D between, dressed in what the slots hold
 * (an empty slot leaves the troop's kit on them), over the player's inventory. Closing it goes back
 * to the party screen.
 */
public final class CompanionGearScreen extends KitContainerScreen<CompanionGearMenu> {

    /** The figure's box in the window: between the armour and the hands. */
    static final Rect STAGE = new Rect(28, 4, 84, 76);

    /** The player's inventory under its label, and the window's foot: as vanilla lays them out. */
    private static final int INVENTORY_HEIGHT = 82;
    private static final int LABEL_ABOVE_BOTTOM = 94;

    private boolean back = true;

    public CompanionGearScreen(CompanionGearMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = CompanionGearMenu.INVENTORY_Y + INVENTORY_HEIGHT;
        inventoryLabelY = imageHeight - LABEL_ABOVE_BOTTOM;
    }

    @Override
    protected boolean writesTitle() {
        return false;
    }

    @Override
    protected List<Region> regions(Ui ui) {
        var stage = Stages.of(ui, this::figure, () -> member().map(PartyWords::name).orElse(getTitle()),
                () -> member().map(shown -> PartyWords.stance(shown.stance())).orElse(Component.empty()),
                () -> List.of(Component.translatable("citymustgrow.party.gear.kit")));
        return List.of(new Region(STAGE, stage));
    }

    private Optional<PartyView.Member> member() {
        return PartyNotes.member(menu.member());
    }

    /** The companion: their body if it is near, else one made here wearing the slots (the kit's where they are empty). */
    private Optional<com.devscafe.citymustgrow.ui.widget.Figure.Model> figure() {
        return member().flatMap(shown -> Figures.of(shown.entity(), shown.face(), worn(shown.gear())));
    }

    /** {@code kit} with what the slots hold over it. */
    Gear worn(Gear kit) {
        var ids = new ArrayList<String>();
        for (var slot : Gear.Slot.values()) {
            var stack = menu.worn(slot.ordinal());
            ids.add(stack.isEmpty() ? kit.worn(slot) : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        }
        return new Gear(ids, kit.dye(), kit.mount());
    }

    /** Closes the menu without going back to the party (client tests). */
    public void closeForGood() {
        back = false;
        onClose();
    }

    @Override
    public void removed() {
        super.removed();
        if (back) {
            PartyNotes.reopen();
        }
    }
}
