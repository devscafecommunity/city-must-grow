package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.Rarity;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;

/**
 * How a skill book looks (decision livros §4): its name is its title, its lore its author, the
 * skill it teaches, how long it takes and how rare it is; its cover takes the skill's colour (the
 * item model tints it from {@code custom_model_data}); a rare book shines. Put on the stack from the
 * book in force, so a book a loot table made with its id alone is dressed the first time it is carried.
 */
public final class BookLooks {

    /** The cover of each skill's books. */
    static final Map<Skill, Integer> COVERS = covers();

    private BookLooks() {
    }

    private static Map<Skill, Integer> covers() {
        var covers = new EnumMap<Skill, Integer>(Skill.class);
        covers.put(Skill.COMBAT, 0xA8322A);
        covers.put(Skill.ARCHERY, 0x3F7A36);
        covers.put(Skill.RIDING, 0x8A5A2E);
        covers.put(Skill.LEADERSHIP, 0x6B3C99);
        covers.put(Skill.TRADE, 0xC49A22);
        covers.put(Skill.ENGINEERING, 0x56687A);
        covers.put(Skill.SPEECH, 0x2E5DA6);
        return java.util.Collections.unmodifiableMap(covers);
    }

    /** The skill's name as the sheet shows it. */
    static Component skill(Skill skill) {
        return Component.translatable("citymustgrow.sheet.skill." + skill.key());
    }

    /** Dresses {@code stack} as {@code book}; a stack dressed so already is left alone. */
    public static void dress(ItemStack stack, Book book) {
        var name = Component.translatable(book.title());
        if (name.equals(stack.get(DataComponents.ITEM_NAME))) {
            return;
        }
        stack.set(DataComponents.ITEM_NAME, name);
        String days = String.format(Locale.ROOT, "%.1f", book.readingTicks() / (double) Book.TICKS_PER_DAY);
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("citymustgrow.reading.lore.author", Component.translatable(book.author()))
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC),
                Component.translatable("citymustgrow.reading.lore.teaches", skill(book.skill()), days).withStyle(ChatFormatting.BLUE),
                Component.translatable("citymustgrow.reading.rarity." + book.rarity().key()).withStyle(ChatFormatting.DARK_GRAY))));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(book.skill().key()),
                List.of(COVERS.get(book.skill()))));
        if (book.rarity() == Rarity.RARE) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
    }
}
