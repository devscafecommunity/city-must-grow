package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Heat;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Metal on its way to being a weapon: the item of a bloom, a workpiece and a part. What it is lies
 * in its {@link Piece} and its {@link HeatMark}; this class names it, tells its state in the
 * tooltip, lets it cool in an inventory, and burns whoever carries it hot without tongs.
 */
public final class MetalItem extends Item {

    /** Ticks between burns of a hot piece carried without tongs. */
    public static final int BURN_EVERY = 40;
    private static final int RED = 0xFFE0502A;
    private static final int WHITE = 0xFFFFE7A8;
    private static final int WARM = 0xFF8C4A3C;

    public MetalItem(Properties properties) {
        super(properties);
    }

    /** A stack of {@code item} carrying {@code piece}, cold. */
    public static ItemStack stack(Item item, Piece piece) {
        var stack = new ItemStack(item);
        stack.set(ForgeContent.piece(), piece);
        dress(stack);
        return stack;
    }

    public static ItemStack part(String part, String material, String quality) {
        var plain = Piece.plain(part, material);
        return stack(ForgeContent.item(ForgeContent.PART), new Piece(plain.part(), material, quality, 1, 0, 0, "none", 0));
    }

    public static ItemStack workpiece(String material, int metal) {
        return stack(ForgeContent.item(ForgeContent.WORKPIECE), Piece.raw(material, metal));
    }

    public static ItemStack bloom(String material) {
        return stack(ForgeContent.item(ForgeContent.BLOOM), Piece.raw(material, 1));
    }

    public static Piece piece(ItemStack stack) {
        return stack.isEmpty() ? null : stack.get(ForgeContent.piece());
    }

    public static boolean is(ItemStack stack, net.minecraft.resources.ResourceKey<Item> key) {
        return !stack.isEmpty() && ForgeContent.bound() && stack.is(ForgeContent.item(key));
    }

    /** The stack's temperature at {@code now}. */
    public static int temperature(ItemStack stack, long now) {
        var mark = stack.get(ForgeContent.heat());
        return mark == null ? 0 : Heat.temperature(mark.coldAt(), now);
    }

    public static Heat.Band band(ItemStack stack, long now) {
        return Heat.band(temperature(stack, now));
    }

    /** Sets the stack to {@code temperature} at {@code now} (0 takes the heat off it) and recolours it. */
    public static void heat(ItemStack stack, int temperature, long now) {
        if (temperature <= 0) {
            stack.remove(ForgeContent.heat());
        } else {
            stack.set(ForgeContent.heat(), new HeatMark(Heat.coldAt(temperature, now), Heat.band(temperature).key()));
        }
        dress(stack);
    }

    /** The model's layer and colour: the part's own drawing, the metal's tint, or the glow of its heat. */
    public static void dress(ItemStack stack) {
        var piece = piece(stack);
        if (piece == null) {
            return;
        }
        var armoury = Armouries.current();
        int tint = armoury.material(piece.material()).map(material -> 0xFF000000 | material.tint()).orElse(-1);
        var mark = stack.get(ForgeContent.heat());
        if (mark != null) {
            tint = switch (mark.band()) {
                case "white" -> WHITE;
                case "red" -> RED;
                case "warm" -> WARM;
                default -> tint;
            };
        }
        String layer = "";
        var part = armoury.part(piece.part());
        if (part.isPresent() && is(stack, ForgeContent.PART)) {
            for (var family : armoury.families()) {
                if (family.slots().contains(part.get().slot()) && part.get().fits(family.id())) {
                    layer = family.frame() + "/" + piece.part();
                    break;
                }
            }
        }
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(layer), List.of(tint)));
    }

    @Override
    public Component getName(ItemStack stack) {
        var piece = piece(stack);
        if (piece == null) {
            return super.getName(stack);
        }
        var material = Component.translatable(piece.material().isEmpty() ? "citymustgrow.forge.material.none"
                : "citymustgrow.weapon.material." + piece.material());
        if (is(stack, ForgeContent.PART)) {
            var part = Component.translatable("citymustgrow.weapon.part." + piece.part());
            return piece.material().isEmpty() ? part : Component.translatable("citymustgrow.forge.part.name", part, material);
        }
        return Component.translatable(getDescriptionId() + ".of", material);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines,
                                TooltipFlag flag) {
        var piece = piece(stack);
        if (piece == null) {
            return;
        }
        var mark = stack.get(ForgeContent.heat());
        if (!piece.material().isEmpty()) {
            String band = mark == null ? "cold" : mark.band();
            lines.accept(Component.translatable("citymustgrow.forge.heat." + band).withStyle(switch (band) {
                case "white" -> ChatFormatting.YELLOW;
                case "red" -> ChatFormatting.RED;
                case "warm" -> ChatFormatting.GOLD;
                default -> ChatFormatting.GRAY;
            }));
        }
        var armoury = Armouries.current();
        if (is(stack, ForgeContent.PART)) {
            lines.accept(line("citymustgrow.forge.tooltip.quality", Component.translatable("citymustgrow.weapon.quality." + piece.quality())));
            if (!piece.material().isEmpty()) {
                lines.accept(line("citymustgrow.forge.tooltip.quench", Component.translatable("citymustgrow.forge.quench." + piece.quench())));
                if (armoury.part(piece.part()).filter(Forging::edged).isPresent()) {
                    lines.accept(line("citymustgrow.forge.tooltip.edge", Component.translatable(
                            "citymustgrow.forge.edge." + ForgeRules.current().edge(piece.grinding()).key())));
                }
            }
        } else {
            lines.accept(line("citymustgrow.forge.tooltip.metal", piece.metal()));
            if (!piece.part().isEmpty()) {
                int needed = armoury.part(piece.part()).flatMap(ForgeRules.current()::need).map(Forging.Need::blows).orElse(0);
                lines.accept(line("citymustgrow.forge.tooltip.template", Component.translatable("citymustgrow.weapon.part." + piece.part())));
                lines.accept(line("citymustgrow.forge.tooltip.progress", piece.hotBlows(), needed));
            }
        }
        if (piece.coldBlows() > 0) {
            lines.accept(Component.translatable("citymustgrow.forge.tooltip.flaws", piece.coldBlows()).withStyle(ChatFormatting.DARK_RED));
        }
    }

    private static Component line(String key, Object... arguments) {
        return Component.translatable(key, arguments).withStyle(ChatFormatting.GRAY);
    }

    /** Whether {@code player} carries tongs (anywhere on them): what lets them hold hot metal. */
    public static ItemStack tongs(Player player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (is(inventory.getItem(slot), ForgeContent.TONGS)) {
                return inventory.getItem(slot);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        var mark = stack.get(ForgeContent.heat());
        if (mark == null) {
            return;
        }
        long now = level.getGameTime();
        var band = Heat.band(mark.coldAt(), now);
        if (band == Heat.Band.COLD) {
            stack.remove(ForgeContent.heat());
            dress(stack);
        } else if (!band.key().equals(mark.band())) {
            stack.set(ForgeContent.heat(), new HeatMark(mark.coldAt(), band.key()));
            dress(stack);
        }
        if (band.workable() && now % BURN_EVERY == 0 && entity instanceof Player player && !player.getAbilities().invulnerable
                && tongs(player).isEmpty()) {
            player.hurtServer(level, level.damageSources().hotFloor(), 1f);
        }
    }
}
