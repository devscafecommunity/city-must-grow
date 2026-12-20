package com.devscafe.citymustgrow.client.arms;

import com.devscafe.citymustgrow.protocol.ArmsView;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Ui;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * The identity tag's «Armas» tab (decision armas-e-maos §7): the seven weapon proficiencies with
 * their levels and bars on the left, with what the hands hold now and the stance they make below; on
 * the right the proficiency picked, with what it gives now and at the next level, in words. Shows the
 * last {@link ArmsView} the server sent (just before each sheet).
 */
public final class ArmsTab {

    private static final int GAUGE = 40;
    private static final Map<Integer, Tone> TONES = Map.of(1, Tone.GOOD, 0, Tone.MUTED, -1, Tone.ALARM);
    private static volatile ArmsView latest = new ArmsView(true, List.of(), ArmsView.Hands.EMPTY);

    private ArmsTab() {
    }

    /** The server sent the player's proficiencies. */
    public static void received(ArmsView view) {
        latest = view;
    }

    public static ArmsView latest() {
        return latest;
    }

    /** The tab's page for {@code view}, with the proficiency at {@code picked} read on the right. */
    public static Box page(Ui ui, ArmsView view, int picked, IntConsumer pick) {
        var list = ui.list(view::lines, ui.lineHeight() + 3, (line, index) -> ui.listRow(
                        ui.text(name(line.proficiency()), Tone.INK).tooltip(tip(line.proficiency())).width(Sizing.fill()),
                        ui.text(Component.literal(Integer.toString(line.level())), Tone.TITLE),
                        ui.gauge(line::fraction, () -> Tone.GOOD).tooltip(xp(line)).width(Sizing.fixed(GAUGE))))
                .selected(line -> view.lines().indexOf(line) == picked)
                .onPick(line -> pick.accept(view.lines().indexOf(line)));
        list.width(Sizing.fill()).height(Sizing.fill());
        Box left = ui.column(list, ui.rule(), hands(ui, view.hands())).gap(2).width(Sizing.fill(4)).height(Sizing.fill());
        return ui.row(left, details(ui, view, picked).width(Sizing.fill(3)).height(Sizing.fill())).gap(4).alignAcross(Align.STRETCH);
    }

    private static Box hands(Ui ui, ArmsView.Hands hands) {
        Box box = ui.column().gap(1).width(Sizing.fill());
        box.add(hand(ui, "citymustgrow.arms.main", hands.mainItem(), hands.mainProficiency()));
        box.add(hand(ui, "citymustgrow.arms.off", hands.offItem(), hands.offProficiency()));
        box.add(ui.text(stance(hands), hands.encumbered() ? Tone.ALARM : Tone.GOOD).wrap().width(Sizing.fill()));
        return box;
    }

    private static Box hand(Ui ui, String label, String item, String proficiency) {
        var what = item.isEmpty() ? Component.translatable("citymustgrow.arms.empty")
                : stack(item).getHoverName().copy().append(Component.literal(" \u00b7 ")).append(proficiency.isEmpty()
                        ? Component.translatable("citymustgrow.arms.no_weapon") : name(proficiency));
        Box row = ui.row(ui.text(Component.translatable(label), Tone.MUTED).width(Sizing.fixed(44))).gap(2).width(Sizing.fill())
                .alignAcross(Align.CENTER);
        row.add(ui.text(what, item.isEmpty() ? Tone.MUTED : Tone.INK).width(Sizing.fill()));
        return row;
    }

    private static Component stance(ArmsView.Hands hands) {
        if (hands.encumbered()) {
            return Component.translatable("citymustgrow.arms.stance.encumbered");
        }
        if (hands.offHandStrike()) {
            return Component.translatable("citymustgrow.arms.stance.off_hand_strike");
        }
        return Component.translatable(hands.shieldBlocks() ? "citymustgrow.arms.stance.shield" : "citymustgrow.arms.stance.none");
    }

    private static Box details(Ui ui, ArmsView view, int picked) {
        Box column = ui.column().gap(1).width(Sizing.fill());
        if (view.lines().isEmpty()) {
            return ui.framed(Frame.PAPER, column);
        }
        var line = view.lines().get(Math.clamp(picked, 0, view.lines().size() - 1));
        column.add(ui.heading(name(line.proficiency())).tooltip(tip(line.proficiency())).width(Sizing.fill()));
        column.add(ui.text(Component.translatable("citymustgrow.arms.now", line.level()), Tone.MUTED).width(Sizing.fill()));
        line.now().forEach(bonus -> column.add(bonus(ui, bonus)));
        if (line.next().isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.arms.mastered"), Tone.GOOD).wrap().width(Sizing.fill()));
        } else {
            column.add(ui.text(Component.translatable("citymustgrow.arms.next", line.level() + 1), Tone.MUTED).width(Sizing.fill()));
            line.next().forEach(bonus -> column.add(bonus(ui, bonus)));
        }
        column.add(ui.rule());
        column.add(ui.text(Component.translatable("citymustgrow.arms.while"), Tone.MUTED).wrap().width(Sizing.fill()));
        return ui.framed(Frame.PAPER, column);
    }

    private static Box bonus(Ui ui, ArmsView.Bonus bonus) {
        return ui.row(ui.text(effect(bonus), TONES.get(ArmsWords.sign(bonus))).wrap().width(Sizing.fill())).width(Sizing.fill());
    }

    /** A bonus in words, for the page and the client tests. */
    public static Component effect(ArmsView.Bonus bonus) {
        return Component.translatable("citymustgrow.arms.effect." + bonus.effect(), ArmsWords.amount(bonus));
    }

    private static Component xp(ArmsView.Line line) {
        return line.span() == 0 ? Component.translatable("citymustgrow.arms.xp.max", line.xp())
                : Component.translatable("citymustgrow.arms.xp", line.into(), line.span());
    }

    public static Component name(String proficiency) {
        return Component.translatable("citymustgrow.arms.proficiency." + proficiency);
    }

    private static Component tip(String proficiency) {
        return Component.translatable("citymustgrow.arms.proficiency." + proficiency + ".tip");
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
    }
}
