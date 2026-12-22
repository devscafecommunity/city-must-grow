package com.devscafe.citymustgrow.common.smith;

import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.weapon.Arming;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * What a weaponsmith sells of the mod's own (decision {@code forja-e-armas} §5), beside its trade's
 * vanilla offers: at each level a weapon, a real stack built from a recipe (its parts the smith's
 * own, from its seed), and a part for those who assemble their own. The better the smith, the better
 * the metal and the make.
 */
public final class SmithWares {

    /** A level's wares: the weapon and its price in emeralds, the part and its price. */
    public record Level(Arming weapon, int price, String part, String partMaterial, int partPrice) {
    }

    /** By trade level, 1 to 5. */
    public static final List<Level> LEVELS = List.of(
            new Level(new Arming("messer", "poor_iron", "common"), 4, "spear_leaf", "wrought_iron", 2),
            new Level(new Arming("spear", "wrought_iron", "common"), 7, "axe_bearded", "wrought_iron", 3),
            new Level(new Arming("arming_sword", "wrought_iron", "balanced"), 12, "guard_straight_cross", "wrought_iron", 2),
            new Level(new Arming("halberd", "steel", "balanced"), 20, "pommel_wheel", "steel", 3),
            new Level(new Arming("arming_sword", "steel", "tempered"), 32, "blade_type_xii", "steel", 12));
    public static final int MAX_USES = 3;
    /** What the forge's manual costs at a smith's first level, in emeralds. */
    public static final int GUIDE_PRICE = 1;

    private SmithWares() {
    }

    /** The offers of the mod's own a villager of {@code profession} gets on reaching {@code level}; none for other trades. */
    public static List<MerchantOffer> offersFor(ResourceKey<VillagerProfession> profession, int level, long seed, String maker) {
        if (!profession.equals(VillagerProfession.WEAPONSMITH) || level < 1 || level > LEVELS.size()) {
            return List.of();
        }
        var wares = LEVELS.get(level - 1);
        var armoury = Armouries.current();
        var offers = new ArrayList<MerchantOffer>();
        if (level == 1) {
            // The craft's manual (decision livros-guia), cheap: the smith would rather be asked less.
            offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, GUIDE_PRICE),
                    com.devscafe.citymustgrow.common.guide.GuideBookItem.stack(com.devscafe.citymustgrow.common.guide.GuideBookItem.MAN_AT_FORGE),
                    12, 1, 0.05f));
        }
        wares.weapon().recipe(armoury, seed + level).map(recipe -> recipe.madeBy(maker)).flatMap(WeaponItem::stack)
                .ifPresent(stack -> offers.add(offer(stack, wares.price(), 5 * level)));
        if (armoury.part(wares.part()).isPresent()) {
            offers.add(offer(MetalItem.part(wares.part(), wares.partMaterial(), "common"), wares.partPrice(), 2 * level));
        }
        return offers;
    }

    private static MerchantOffer offer(ItemStack stack, int emeralds, int xp) {
        return new MerchantOffer(new ItemCost(Items.EMERALD, emeralds), stack, MAX_USES, xp, 0.05f);
    }
}
