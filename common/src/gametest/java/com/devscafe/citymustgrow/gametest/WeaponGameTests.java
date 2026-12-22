package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.item.CreativeTabs;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import com.devscafe.citymustgrow.core.weapon.DamageKind;
import com.devscafe.citymustgrow.core.weapon.HitRules;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.core.weapon.WeaponRecipe;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * Weapons by parts (decision forja-e-armas): a weapon is a recipe on a stack of the one weapon item,
 * with everything it comes to written on the stack, and its kind of hit matters against armour.
 */
final class WeaponGameTests {

    /**
     * The height a charge starts from, the blocks it covers each tick (five a second), the look of
     * who charges down, and the ticks it is over by (some twenty to come down, and a few more).
     */
    private static final int CHARGE_FROM = 9;
    private static final double CHARGE_STEP = 0.25;
    private static final float STRAIGHT_DOWN = 90f;
    private static final int CHARGE_TICKS = 30;

    private WeaponGameTests() {
    }

    private static WeaponRecipe sword() {
        return WeaponRecipe.of("arming_sword", "blade_type_xii", "guard_straight_cross", "grip_leather", "pommel_wheel", "steel",
                "balanced", "Mestre Anes", 77);
    }

    // NeoForge deprecates the plain buffer for one that names the connection; the plain one is what both loaders have.
    @SuppressWarnings("deprecation")
    static void aWeaponIsARecipeOnAStackWithAllItComesTo(GameTestHelper helper) {
        var armoury = Armouries.current();
        var recipe = sword();
        var stats = armoury.stats(recipe).orElseThrow();
        var stack = WeaponItem.stack(recipe).orElseThrow();

        helper.assertTrue(stack.is(WeaponItem.get()), "every weapon is the one weapon item");
        helper.assertTrue(WeaponItem.recipe(stack).filter(recipe::equals).isPresent(), "the stack should carry its recipe");
        // Saved and loaded, and sent to a client: the recipe and all that was written come back.
        var registries = helper.getLevel().registryAccess();
        var ops = registries.createSerializationContext(NbtOps.INSTANCE);
        var saved = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
        var loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
        helper.assertTrue(WeaponItem.recipe(loaded).filter(recipe::equals).isPresent(), "a saved weapon should load with its recipe, got "
                + WeaponItem.recipe(loaded));
        helper.assertTrue(sameWeapon(stack, loaded), "a saved weapon should load as it was: " + loaded.getComponents());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        ItemStack.STREAM_CODEC.encode(buffer, stack);
        var sent = ItemStack.STREAM_CODEC.decode(buffer);
        helper.assertTrue(WeaponItem.recipe(sent).filter(recipe::equals).isPresent(), "a weapon sent to a client should keep its recipe");
        helper.assertTrue(sameWeapon(stack, sent), "a weapon sent to a client should arrive as it was: " + sent.getComponents());

        var modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        double damage = modifiers.compute(Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
        double speed = modifiers.compute(Attributes.ATTACK_SPEED, 4.0, EquipmentSlot.MAINHAND);
        helper.assertTrue(Math.abs(damage - stats.attackDamage()) < 1e-6, "attack damage should be " + stats.attackDamage() + ", got " + damage);
        helper.assertTrue(Math.abs(speed - stats.attackSpeed()) < 1e-6, "attack speed should be " + stats.attackSpeed() + ", got " + speed);
        helper.assertTrue(stack.getMaxDamage() == stats.durability() && stack.isDamageableItem(), "it should wear out in "
                + stats.durability() + " uses, got " + stack.getMaxDamage());
        helper.assertTrue(stack.getMaxStackSize() == 1, "weapons do not stack");
        helper.assertTrue(WeaponItem.kind(stack).filter(kind -> kind == DamageKind.CUT).isPresent(), "this blade cuts");
        var model = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        helper.assertTrue(model.strings().equals(java.util.List.of("sword/blade_type_xii", "sword/guard_straight_cross",
                "sword/grip_leather", "sword/pommel_wheel")), "the model should be told each slot's layer, got " + model.strings());
        helper.assertTrue(model.colors().size() == 1
                && (model.colors().get(0) & 0xFFFFFF) == armoury.material("steel").orElseThrow().tint(), "and the material's tint");
        helper.assertTrue(stack.get(DataComponents.LORE).lines().size() == 7, "the lore tells kind, hold, mass, length, balance, parts and maker");
        helper.assertTrue(stack.getHoverName().getString().length() > 0 && stack.get(DataComponents.CUSTOM_NAME) == null,
                "it is named by what it is, not renamed");

        // A spear reaches further; a mace knocks back; an axe takes a shield down, a sword does not.
        var spear = WeaponItem.stack(WeaponRecipe.of("spear", "spear_leaf", "", "shaft_spear", "", "steel", "common", "", 0)).orElseThrow();
        double reach = spear.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ENTITY_INTERACTION_RANGE, 3.0, EquipmentSlot.MAINHAND);
        helper.assertTrue(reach > 4.0, "a spear should reach further than the arm, got " + reach);
        var mace = WeaponItem.stack(WeaponRecipe.of("mace", "mace_flanged", "", "haft_short", "", "steel", "common", "", 0)).orElseThrow();
        helper.assertTrue(mace.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ATTACK_KNOCKBACK, 0.0, EquipmentSlot.MAINHAND)
                == HitRules.DEFAULTS.bluntKnockback(), "a mace should knock back");
        var axe = WeaponItem.stack(WeaponRecipe.of("one_handed_axe", "axe_bearded", "", "haft_short", "", "steel", "common", "", 0))
                .orElseThrow();
        helper.assertTrue(axe.get(DataComponents.WEAPON).disableBlockingForSeconds() == (float) HitRules.DEFAULTS.axeDisableSeconds(),
                "an axe should take a raised shield down");
        helper.assertTrue(stack.get(DataComponents.WEAPON).disableBlockingForSeconds() == 0f, "a sword should not");

        // What is not a weapon makes no stack; the creative tab's sample is one of each family in each material.
        helper.assertTrue(WeaponItem.stack(WeaponRecipe.of("spear", "blade_type_xii", "", "shaft_spear", "", "steel", "common", "", 0))
                .isEmpty(), "a sword blade on a spear shaft is not a weapon");
        int sample = CreativeTabs.sampleWeapons().size();
        int wanted = armoury.families().size() * armoury.materials().size();
        helper.assertTrue(sample == wanted, "the weapons tab should show " + wanted + " weapons, got " + sample);
        for (var slot : Slot.values()) {
            helper.assertTrue(recipe.part(slot).isPresent(), "a sword has every slot");
        }
        helper.succeed();
    }

    /**
     * Whether two stacks are the same weapon in all that was written on them. Not vanilla's
     * {@code isSameItemSameComponents}: the damage type is written as a key and comes back from a
     * save or a packet as the registry's own holder, the same type but not an equal component.
     */
    private static boolean sameWeapon(ItemStack one, ItemStack other) {
        for (var type : java.util.List.of(DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.CUSTOM_MODEL_DATA,
                DataComponents.MAX_DAMAGE, DataComponents.MAX_STACK_SIZE, DataComponents.WEAPON, DataComponents.LORE,
                DataComponents.ITEM_NAME)) {
            if (!java.util.Objects.equals(one.get(type), other.get(type))) {
                return false;
            }
        }
        return one.is(other.getItem()) && WeaponItem.kind(one).equals(WeaponItem.kind(other)) && WeaponItem.kind(one).isPresent()
                && one.getComponents().size() == other.getComponents().size();
    }

    /** The same weapon but for its damage, so two kinds of hit are compared at the same base damage. */
    private static ItemStack withDamage(ItemStack stack, double damage) {
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build());
        return stack;
    }

    /** A pig that stays where it is put, with 40 of health and {@code armour} points of armour. */
    private static LivingEntity target(GameTestHelper helper, int height, double armour) {
        // One above the other in the test's own column of air: beside it stand other tests' walls.
        var pig = helper.spawnWithNoFreeWill(EntityType.PIG, 0, height, 0);
        pig.setNoGravity(true);
        pig.getAttribute(Attributes.ARMOR).setBaseValue(armour);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
        pig.setHealth(40);
        return pig;
    }

    /**
     * A pole weapon that thrusts is set in rest as vanilla's spear is (the player's feedback: «vanilla
     * lances can be put forward, ours cannot»): it carries vanilla's own iron spear's
     * {@code minecraft:kinetic_weapon} and {@code minecraft:use_effects}, so using it holds it out
     * and a charge strikes with it, and it stabs where it swung. What cuts, or is held in one hand,
     * is not.
     */
    static void aPoleWeaponThatThrustsIsSetInRestAsVanillasSpear(GameTestHelper helper) {
        var spear = WeaponItem.stack(WeaponRecipe.of("spear", "spear_leaf", "", "shaft_spear", "", "steel", "common", "", 0)).orElseThrow();
        var pike = WeaponItem.stack(WeaponRecipe.of("pike", "pike_square", "", "shaft_pike", "", "steel", "common", "", 0)).orElseThrow();
        var vanilla = new ItemStack(Items.IRON_SPEAR);
        for (var thrusting : List.of(spear, pike)) {
            helper.assertTrue(vanilla.get(DataComponents.KINETIC_WEAPON).equals(thrusting.get(DataComponents.KINETIC_WEAPON)),
                    "a spear should be set in rest as vanilla's iron spear, got " + thrusting.get(DataComponents.KINETIC_WEAPON));
            helper.assertTrue(vanilla.get(DataComponents.USE_EFFECTS).equals(thrusting.get(DataComponents.USE_EFFECTS)),
                    "a spear held out should slow no more than vanilla's, got " + thrusting.get(DataComponents.USE_EFFECTS));
            helper.assertTrue(thrusting.getUseAnimation() == ItemUseAnimation.SPEAR, "a spear in use is held as a spear");
            var swing = thrusting.get(DataComponents.SWING_ANIMATION);
            helper.assertTrue(swing != null && swing.type() == SwingAnimationType.STAB && swing.duration() > 0, "a spear stabs, got " + swing);
        }
        var cutting = WeaponItem.stack(WeaponRecipe.of("halberd", "halberd_glaive", "", "shaft_pole", "", "steel", "common", "", 0))
                .orElseThrow();
        for (var other : List.of(WeaponItem.stack(sword()).orElseThrow(), cutting)) {
            helper.assertTrue(!other.has(DataComponents.KINETIC_WEAPON) && other.getUseAnimation() == ItemUseAnimation.NONE,
                    "what cuts or is held in one hand is not set in rest: " + WeaponItem.recipe(other));
            var swing = other.get(DataComponents.SWING_ANIMATION);
            helper.assertTrue(swing == null || swing.type() != SwingAnimationType.STAB, "and swings as it did, got " + swing);
        }
        var player = GameTestSupport.connectPlayer(helper, "Lanceiro");
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, spear);
            spear.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.isUsingItem() && player.getUseItem() == spear, "using a spear should hold it out");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /**
     * Set in rest it strikes by the charge, with no blow struck, in a mob's hands as in a player's.
     * A mob has no arm's reach of its own to tell (only a player has the attribute): the weapon
     * tells its reach itself, or the first monster to pick one up and level it would stop the server.
     *
     * <p>Who charges here is a wolf, not a monster: a monster is a threat on the land of the villages
     * of the tests beside, and their guards and works answer it.
     */
    static void aPoleWeaponSetInRestStrikesByTheChargeWhoeverCarriesIt(GameTestHelper helper) {
        var spear = WeaponItem.stack(WeaponRecipe.of("spear", "spear_leaf", "", "shaft_spear", "", "steel", "common", "", 0)).orElseThrow();
        var pig = target(helper, 2, 0);
        var charger = helper.spawnWithNoFreeWill(EntityType.WOLF, 0, CHARGE_FROM, 0);
        charger.setNoGravity(true);
        charger.setItemSlot(EquipmentSlot.MAINHAND, spear);
        charger.startUsingItem(InteractionHand.MAIN_HAND);
        // The charge: down the test's own column of air onto the pig, stopping short of treading on it.
        // The look is given again each tick: a mob with nothing to look at looks ahead again.
        helper.onEachTick(() -> {
            charger.setXRot(STRAIGHT_DOWN);
            if (charger.getY() > pig.getY() + pig.getBbHeight() + 1) {
                charger.setPos(charger.getX(), charger.getY() - CHARGE_STEP, charger.getZ());
            }
        });
        helper.runAfterDelay(CHARGE_TICKS, () -> {
            float left = pig.getHealth();
            boolean levelled = charger.isUsingItem();
            charger.discard();
            pig.discard();
            helper.assertTrue(levelled, "a mob should hold a spear out for as long as it means to");
            helper.assertTrue(left < 40, "the charge should have struck the pig, its health is " + left);
            helper.succeed();
        });
    }

    static void aThrustGoesThroughArmourThatTurnsACut(GameTestHelper helper) {
        var level = helper.getLevel();
        var cut = withDamage(WeaponItem.stack(WeaponRecipe.of("arming_sword", "blade_type_xii", "guard_straight_cross", "grip_leather",
                "pommel_wheel", "steel", "common", "", 0)).orElseThrow(), 6);
        var thrust = withDamage(WeaponItem.stack(WeaponRecipe.of("arming_sword", "blade_type_xv", "guard_straight_cross", "grip_leather",
                "pommel_wheel", "steel", "common", "", 0)).orElseThrow(), 6);
        var blow = withDamage(WeaponItem.stack(WeaponRecipe.of("mace", "mace_flanged", "", "haft_short", "", "steel", "common", "", 0))
                .orElseThrow(), 6);
        helper.assertTrue(WeaponItem.kind(thrust).filter(kind -> kind == DamageKind.PIERCE).isPresent(), "a type XV blade thrusts");
        var forCut = target(helper, 2, 16);
        var forThrust = target(helper, 4, 16);
        var forBlow = target(helper, 6, 16);
        var bare = target(helper, 8, 0);
        var attacker = helper.spawnWithNoFreeWill(EntityType.HUSK, 0, 10, 0);
        attacker.setNoGravity(true);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, cut);
        helper.runAfterDelay(3, () -> {
            attacker.doHurtTarget(level, forCut);
            attacker.setItemSlot(EquipmentSlot.MAINHAND, thrust);
        });
        helper.runAfterDelay(6, () -> {
            attacker.doHurtTarget(level, forThrust);
            attacker.doHurtTarget(level, bare);
            attacker.setItemSlot(EquipmentSlot.MAINHAND, blow);
        });
        helper.runAfterDelay(9, () -> {
            float before = forBlow.getHealth();
            attacker.doHurtTarget(level, forBlow);
            float byCut = 40 - forCut.getHealth();
            float byThrust = 40 - forThrust.getHealth();
            float byBlow = before - forBlow.getHealth();
            float onBare = 40 - bare.getHealth();
            var thrustSource = forThrust.getLastDamageSource();
            var cutSource = forCut.getLastDamageSource();
            boolean typed = thrustSource != null && thrustSource.is(WeaponItem.damageType(DamageKind.PIERCE))
                    && cutSource != null && cutSource.is(WeaponItem.damageType(DamageKind.CUT));
            // What the rules say each hit leaves after 16 points of armour, from the damage the husk deals.
            double dealt = attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
            double wantedCut = HitRules.afterArmour(dealt, 16, 0);
            double wantedThrust = HitRules.afterArmour(dealt, 16 * (1 - HitRules.DEFAULTS.pierceArmourIgnored()), 0);
            double wantedBlow = HitRules.afterArmour(dealt, 16 * (1 - HitRules.DEFAULTS.bluntArmourIgnored()), 0);
            for (var each : java.util.List.of(forCut, forThrust, forBlow, bare, attacker)) {
                each.discard();
            }
            helper.assertTrue(byCut > 0, "the cut should hurt, did " + byCut);
            helper.assertTrue(byThrust > byCut + 0.5f, "a thrust should do more than a cut through armour: " + byThrust + " against " + byCut);
            helper.assertTrue(byBlow > byThrust, "a blow should ignore more armour than a thrust: " + byBlow + " against " + byThrust);
            helper.assertTrue(Math.abs(byCut - wantedCut) < 0.05, "a cut should leave " + wantedCut + " of " + dealt + ", left " + byCut);
            helper.assertTrue(Math.abs(byThrust - wantedThrust) < 0.05, "a thrust should leave " + wantedThrust + ", left " + byThrust);
            helper.assertTrue(Math.abs(byBlow - wantedBlow) < 0.05, "a blow should leave " + wantedBlow + ", left " + byBlow);
            helper.assertTrue(Math.abs(onBare - dealt) < 0.05, "bare skin takes the thrust whole and no more: " + onBare + " of " + dealt);
            helper.assertTrue(typed, "the hits should be of the weapons' damage types, were " + cutSource + " and " + thrustSource);
            helper.succeed();
        });
    }
}
