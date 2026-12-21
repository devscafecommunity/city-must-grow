package com.devscafe.citymustgrow.client.governance;

import com.devscafe.citymustgrow.protocol.GovernPanel;
import java.util.List;
import net.minecraft.network.chat.Component;

/** The words of the governance screen: one lang key per factor, stage, tax and decree (decision direito-de-reinar §7). */
public final class GovernWords {

    /** The factors, stages, taxes and decrees the server sends, in the order the screen shows them. */
    public static final List<String> FACTORS = List.of("food", "safety", "taxes", "wages", "decree");
    public static final List<String> STAGES = List.of("content", "calm", "complaining", "rioting", "revolt");
    public static final List<String> TAXES = List.of("none", "low", "medium", "high");
    public static final List<String> DECREES = List.of("feast", "rationing", "martial_law");
    /** The other words the screen uses. */
    public static final List<String> WORDS = List.of("title", "king", "young", "contentment", "trend", "purse", "collect",
            "tax", "garrison", "soldiers", "recruit", "dismiss", "garrison.open", "decrees", "decree.none", "decree.active",
            "lately", "lately.none", "stock", "factor.tip");

    private GovernWords() {
    }

    public static String key(String word) {
        return "citymustgrow.governance." + word;
    }

    public static Component factor(String factor) {
        return Component.translatable(key("factor." + factor));
    }

    public static Component stage(String stage) {
        return Component.translatable(key("stage." + stage));
    }

    public static Component tax(String tax) {
        return Component.translatable(key("tax." + tax));
    }

    public static Component decree(String decree) {
        return Component.translatable(key("decree.name." + decree));
    }

    /** "+2", "0", "-3". */
    public static String signed(int value) {
        return value > 0 ? "+" + value : Integer.toString(value);
    }

    /** "Food +2 · Safety +1 · ..." */
    public static Component factors(List<GovernPanel.Mood> moods) {
        var line = Component.empty();
        for (int i = 0; i < moods.size(); i++) {
            var mood = moods.get(i);
            line.append(i == 0 ? "" : " · ").append(factor(mood.factor())).append(" " + signed(mood.value()));
        }
        return line;
    }

    /** Every key the screen may ask for. */
    public static List<String> keys() {
        var keys = new java.util.ArrayList<String>();
        FACTORS.forEach(factor -> keys.add(key("factor." + factor)));
        STAGES.forEach(stage -> keys.add(key("stage." + stage)));
        TAXES.forEach(tax -> keys.add(key("tax." + tax)));
        DECREES.forEach(decree -> keys.add(key("decree.name." + decree)));
        DECREES.forEach(decree -> keys.add(key("decree.tip." + decree)));
        WORDS.forEach(word -> keys.add(key(word)));
        return keys;
    }
}
