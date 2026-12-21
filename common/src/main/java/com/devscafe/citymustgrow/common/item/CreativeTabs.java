package com.devscafe.citymustgrow.common.item;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.building.BuildersTableBlocks;
import com.devscafe.citymustgrow.common.contract.ContractBlocks;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.map.KingdomMapItem;
import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.common.trade.TradingDeskBlocks;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The mod's own tabs of the creative inventory (decision forja-e-armas, section 9), and what goes
 * in each: the one list both loaders read, so they cannot drift. A loader builds each tab with its
 * own builder and hands {@link #title}, {@link #icon} and {@link #contents} to it.
 */
public enum CreativeTabs {
    /** The kingdom's map, the village's tables and workstations, contracts. */
    VILLAGE("village"),
    /** The forge's stations, tools, metals and parts (phase 2 fills it; a sample of metalwork until then). */
    FORGE("forge"),
    /** One assembled weapon of each family in each material. */
    WEAPONS("weapons"),
    /** The Pilgrim's Garb and the sets to come. */
    GARMENTS("garments");

    /** The quality the weapons' tab shows. */
    public static final String SAMPLE_QUALITY = "common";

    private final Identifier id;

    CreativeTabs(String name) {
        this.id = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, name);
    }

    public Identifier id() {
        return id;
    }

    public ResourceKey<CreativeModeTab> key() {
        return ResourceKey.create(Registries.CREATIVE_MODE_TAB, id);
    }

    public Component title() {
        return Component.translatable("citymustgrow.item_group." + id.getPath());
    }

    /** The tab's icon: an item of ours. */
    public Supplier<ItemStack> icon() {
        return () -> switch (this) {
            case VILLAGE -> new ItemStack(KingdomMapItem.get());
            case FORGE -> weapon("war_hammer", "wrought_iron").orElseGet(() -> new ItemStack(OwnProfession.CHARCOAL_BURNER.block()));
            case WEAPONS -> weapon("arming_sword", "steel").orElseGet(() -> new ItemStack(WeaponItem.get()));
            case GARMENTS -> new ItemStack(Wearables.cloak());
        };
    }

    /** What the tab shows, in order. */
    public List<ItemStack> contents() {
        var stacks = new ArrayList<ItemStack>();
        switch (this) {
            case VILLAGE -> {
                stacks.add(new ItemStack(KingdomMapItem.get()));
                for (var id : List.of(VillageBoardBlocks.ITEM_KEY, BuildersTableBlocks.ITEM_KEY, TradingDeskBlocks.ITEM_KEY,
                        com.devscafe.citymustgrow.common.defense.StrategistTableBlocks.ITEM_KEY,
                        com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks.ITEM_KEY, ContractBlocks.ITEM_KEY)) {
                    BuiltInRegistries.ITEM.getOptional(id.identifier()).filter(item -> item != Items.AIR)
                            .ifPresent(item -> stacks.add(new ItemStack(item)));
                }
                for (var own : OwnProfession.values()) {
                    if (own != OwnProfession.CHARCOAL_BURNER) {
                        stacks.add(new ItemStack(own.block()));
                    }
                }
            }
            case FORGE -> stacks.addAll(forge());
            case WEAPONS -> stacks.addAll(sampleWeapons());
            case GARMENTS -> {
                for (var piece : Wearables.all()) {
                    stacks.add(new ItemStack(piece));
                }
            }
        }
        return stacks;
    }

    /**
     * One valid weapon of each family in each material, always the same ones: for the n-th material
     * the n-th combination of the family's parts, so the row of a family shows different parts.
     */
    public static List<ItemStack> sampleWeapons() {
        var armoury = Armouries.current();
        var stacks = new ArrayList<ItemStack>();
        for (var family : armoury.families()) {
            int nth = 0;
            for (var material : armoury.materials()) {
                var all = armoury.combinations(family.id(), material.id(), SAMPLE_QUALITY);
                if (!all.isEmpty()) {
                    int step = Math.max(1, all.size() / Math.max(1, armoury.materials().size()));
                    WeaponItem.stack(armoury, all.get(Math.floorMod(nth * step, all.size()))).ifPresent(stacks::add);
                }
                nth++;
            }
        }
        return stacks;
    }

    /**
     * The forge's tab: the charcoal kiln, the six stations in the order metal visits them, the tools,
     * a bloom and a workpiece of each metal, and every part (the metal ones in wrought iron).
     */
    public static List<ItemStack> forge() {
        var stacks = new ArrayList<ItemStack>();
        stacks.add(new ItemStack(OwnProfession.CHARCOAL_BURNER.block()));
        if (!com.devscafe.citymustgrow.common.forge.ForgeContent.bound()) {
            return stacks;
        }
        for (var station : com.devscafe.citymustgrow.common.forge.Station.values()) {
            stacks.add(new ItemStack(station.block()));
        }
        stacks.add(new ItemStack(com.devscafe.citymustgrow.common.forge.ForgeContent.item(com.devscafe.citymustgrow.common.forge.ForgeContent.HAMMER)));
        stacks.add(new ItemStack(com.devscafe.citymustgrow.common.forge.ForgeContent.item(com.devscafe.citymustgrow.common.forge.ForgeContent.TONGS)));
        var armoury = Armouries.current();
        for (var material : armoury.materials()) {
            stacks.add(com.devscafe.citymustgrow.common.forge.MetalItem.bloom(material.id()));
        }
        for (var material : armoury.materials()) {
            stacks.add(com.devscafe.citymustgrow.common.forge.MetalItem.workpiece(material.id(), 2));
        }
        for (var part : armoury.parts()) {
            stacks.add(com.devscafe.citymustgrow.common.forge.MetalItem.part(part.id(), part.metal() ? "wrought_iron" : "", SAMPLE_QUALITY));
        }
        return stacks;
    }

    private static java.util.Optional<ItemStack> weapon(String family, String material) {
        var armoury = Armouries.current();
        return armoury.sample(family, material, SAMPLE_QUALITY, 0).flatMap(recipe -> WeaponItem.stack(armoury, recipe));
    }
}
