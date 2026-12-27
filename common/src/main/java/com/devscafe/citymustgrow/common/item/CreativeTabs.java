package com.devscafe.citymustgrow.common.item;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.arms.WeaponItems;
import com.devscafe.citymustgrow.common.building.BuildersTableBlocks;
import com.devscafe.citymustgrow.common.cartography.CartographersHandItem;
import com.devscafe.citymustgrow.common.commerce.HorseDeedItem;
import com.devscafe.citymustgrow.common.commerce.LuxuryItems;
import com.devscafe.citymustgrow.common.contract.ContractBlocks;
import com.devscafe.citymustgrow.common.governance.RightToRuleItem;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.map.KingdomMapItem;
import com.devscafe.citymustgrow.common.party.CaravanMasterItem;
import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.common.reading.Books;
import com.devscafe.citymustgrow.common.reading.Readings;
import com.devscafe.citymustgrow.common.sheet.IdentityTagItem;
import com.devscafe.citymustgrow.common.trade.TradingDeskBlocks;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import java.util.ArrayList;
import java.util.Arrays;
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
 * own builder and hands {@link #title}, {@link #icon} and {@link #contents} to it. Everything the
 * mod registers is on one of these pages and on none of vanilla's.
 */
public enum CreativeTabs {
    /** The tools of rule and of the road, the village's tables and workstations, contracts. */
    VILLAGE("village", () -> new ItemStack(KingdomMapItem.get()), CreativeTabs::village),
    /** The forge's stations, tools, metals and parts. */
    FORGE("forge", () -> weapon("war_hammer", "wrought_iron").orElseGet(() -> new ItemStack(OwnProfession.CHARCOAL_BURNER.block())),
            CreativeTabs::forge),
    /** One assembled weapon of each family in each material, then the plain iron set's shields. */
    WEAPONS("weapons", () -> weapon("arming_sword", "steel").orElseGet(() -> new ItemStack(WeaponItem.get())), CreativeTabs::weapons),
    /** The Pilgrim's Garb and the sets to come. */
    GARMENTS("garments", () -> new ItemStack(Wearables.cloak()), CreativeTabs::garments),
    /** The trades' goods, the horse deed and a copy of each book. */
    GOODS("goods", () -> new ItemStack(HorseDeedItem.get()), CreativeTabs::goods);

    /** The quality the weapons' tab shows. */
    public static final String SAMPLE_QUALITY = "common";

    private final Identifier id;
    private final Supplier<ItemStack> icon;
    private final Supplier<List<ItemStack>> contents;

    CreativeTabs(String name, Supplier<ItemStack> icon, Supplier<List<ItemStack>> contents) {
        this.id = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, name);
        this.icon = icon;
        this.contents = contents;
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
        return icon;
    }

    /** What the tab shows, in order. */
    public List<ItemStack> contents() {
        return contents.get();
    }

    /** The village's tab: what a ruler and a traveller carry, then the tables, the chest, the contract and the workstations. */
    public static List<ItemStack> village() {
        var stacks = new ArrayList<ItemStack>();
        for (var tool : List.of(KingdomMapItem.get(), IdentityTagItem.get(), CartographersHandItem.get(), RightToRuleItem.get(),
                CaravanMasterItem.get())) {
            stacks.add(new ItemStack(tool));
        }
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
        return stacks;
    }

    /** The weapons' tab: the forge's sample, the fletcher's bows (decision arco-e-flecheiro, phase 1),
     * then the shields of the plain iron set (the only ones of it still here: the melee weapons and
     * the javelin are superseded by the forge's crafted ones, a javelin of its own design still to
     * come, playtest 2026-12-26). */
    public static List<ItemStack> weapons() {
        var stacks = new ArrayList<ItemStack>(sampleWeapons());
        com.devscafe.citymustgrow.common.arms.BowItems.items().forEach(item -> stacks.add(new ItemStack(item)));
        WeaponItems.shields().forEach(item -> stacks.add(new ItemStack(item)));
        return stacks;
    }

    public static List<ItemStack> garments() {
        return Arrays.stream(Wearables.all()).map(ItemStack::new).toList();
    }

    /** The goods' tab: the trades' goods of no use but their worth, the horse deed, and a copy of each shipped book. */
    public static List<ItemStack> goods() {
        var stacks = new ArrayList<ItemStack>();
        LuxuryItems.items().forEach(item -> stacks.add(new ItemStack(item)));
        stacks.add(new ItemStack(HorseDeedItem.get()));
        Books.all().values().forEach(book -> stacks.add(Readings.stack(book)));
        stacks.addAll(com.devscafe.citymustgrow.common.guide.GuideBookItem.shippedStacks());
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
