package com.devscafe.citymustgrow.client.sheet;

import com.devscafe.citymustgrow.client.quest.QuestScreen;
import com.devscafe.citymustgrow.protocol.PlayerSheetView;
import com.devscafe.citymustgrow.protocol.QuestView;
import com.devscafe.citymustgrow.protocol.SheetAct;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The player's character sheet, opened with the identity tag (decision ficha-do-jogador §7): a mix
 * of Kingdom Come's player screen, Warband's character screen and Bannerlord's perks. Four tabs:
 * the character (the figure's place, the main level and the skills with their bars), the perks (a
 * skill's tiers, each perk picked to read it and taken if the server allows), the journal of missions
 * and the statistics. Everything shown is what the server sent; a perk taken is asked of it.
 */
public final class SheetScreen extends KitScreen {

    /** The sheet's tabs, in order. */
    public enum Tab { CHARACTER, PERKS, ARMS, QUESTS, STATS, READING }

    private static final int PAGE = 150;
    private static final int GAUGE = 56;
    private static final int TIER_LABEL = 52;

    /** How each standing with a perk shows: the mark on its button and the tone of its line. */
    private record Look(String mark, Tone tone) {
    }

    private static final Map<PlayerSheetView.State, Look> LOOKS = Map.of(
            PlayerSheetView.State.TAKEN, new Look("\u2714 ", Tone.GOOD),
            PlayerSheetView.State.OPEN, new Look("+ ", Tone.ACCENT),
            PlayerSheetView.State.LOCKED, new Look("", Tone.MUTED),
            PlayerSheetView.State.EXCLUDED, new Look("\u2013 ", Tone.MUTED));
    /** A perk learned from a book, beside the one chosen of its pair. */
    private static final Look BOOK = new Look("\u2714 ", Tone.ACCENT);

    private PlayerSheetView sheet;
    private final Consumer<CustomPacketPayload> server;
    private Tab tab = Tab.CHARACTER;
    private int skill;
    private Optional<String> perk = Optional.empty();
    private int quest;
    private int proficiency;

    public SheetScreen(PlayerSheetView sheet, Consumer<CustomPacketPayload> server) {
        super(Component.translatable("citymustgrow.sheet.title", sheet.name()));
        this.sheet = sheet;
        this.server = server;
    }

    /** The server sent the sheet again (a perk taken, or refused): shown in place, the same tab and perk picked. */
    public void update(PlayerSheetView fresh) {
        sheet = fresh;
        rebuild();
    }

    /** The server sent the player's reading again (decision livros): shown in place. */
    public void readingChanged() {
        rebuild();
    }

    public PlayerSheetView sheet() {
        return sheet;
    }

    public Tab tab() {
        return tab;
    }

    /** Shows {@code shown} (client tests and the tabs). */
    public void show(Tab shown) {
        tab = shown;
        rebuild();
    }

    /** Picks the skill at {@code index} on the perks tab (client tests and its list). */
    public void pickSkill(int index) {
        skill = Math.floorMod(index, Math.max(1, sheet.skills().size()));
        perk = Optional.empty();
        rebuild();
    }

    /** Picks the perk {@code id} to read it (client tests and its button). */
    public void pickPerk(String id) {
        perk = Optional.of(id);
        rebuild();
    }

    /** Picks the weapon proficiency at {@code index} on the arms tab (client tests and its list). */
    public void pickProficiency(int index) {
        proficiency = index;
        rebuild();
    }

    /** The server sent the weapon proficiencies again: shown in place. */
    public void refreshArms() {
        rebuild();
    }

    /** Picks the mission at {@code index} on the missions tab. */
    public void pickQuest(int index) {
        quest = index;
        rebuild();
    }

    /** The perk picked, if any (client tests). */
    public Optional<PlayerSheetView.PerkLine> picked() {
        return perk.flatMap(id -> sheet.perks().stream().filter(line -> line.id().equals(id)).findFirst());
    }

    @Override
    protected int maxWidth() {
        return 400;
    }

    @Override
    protected int maxHeight() {
        return 232;
    }

    @Override
    protected Widget build(Ui ui) {
        var title = ui.row(ui.text(getTitle(), Tone.ON_WOOD).width(Sizing.fill()),
                ui.badge(Component.translatable("citymustgrow.sheet.main_level", sheet.mainLevel()), Tone.ACCENT)).gap(4)
                .width(Sizing.fill());
        var names = List.<Component>of(Component.translatable("citymustgrow.sheet.tab.character"),
                Component.translatable("citymustgrow.sheet.tab.perks", sheet.points()),
                Component.translatable("citymustgrow.arms.tab"),
                Component.translatable("citymustgrow.sheet.tab.quests", sheet.quests().size()),
                Component.translatable("citymustgrow.sheet.tab.stats"),
                Component.translatable("citymustgrow.reading.tab"));
        var page = switch (tab) {
            case CHARACTER -> character(ui);
            case PERKS -> perks(ui);
            case ARMS -> com.devscafe.citymustgrow.client.arms.ArmsTab.page(ui, com.devscafe.citymustgrow.client.arms.ArmsTab.latest(),
                    proficiency, this::pickProficiency);
            case QUESTS -> quests(ui);
            case STATS -> stats(ui);
            case READING -> com.devscafe.citymustgrow.client.reading.ReadingPage.of(ui,
                    com.devscafe.citymustgrow.client.reading.ReadingNotes.latest(),
                    com.devscafe.citymustgrow.client.reading.ReadingNotes::carried);
        };
        var footer = ui.footer();
        if (!sheet.enabled()) {
            footer.add(ui.text(Component.translatable("citymustgrow.sheet.off"), Tone.ALARM));
        }
        footer.add(ui.spacer(), ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64)));
        return ui.window(ui.framed(Frame.PLANK, title).width(Sizing.fill()),
                ui.tabs(names, () -> tab.ordinal(), chosen -> show(Tab.values()[chosen])).width(Sizing.fill()),
                page.width(Sizing.fill()).height(Sizing.fixed(PAGE)), footer);
    }

    // ---- Character (Kingdom Come) -------------------------------------------------------------

    private Box character(Ui ui) {
        // The player whole, in 3D, as the people are drawn on their cards (decision ui-kit, figures).
        Widget stage = com.devscafe.citymustgrow.client.figure.Stages.of(ui, SheetScreen::ownFigure,
                () -> Component.literal(sheet.name()),
                () -> Component.translatable("citymustgrow.sheet.main_level", sheet.mainLevel()));
        Box left = ui.column(stage,
                ui.gauge(() -> sheet.mainProgress() / 1000.0, () -> Tone.ACCENT)
                        .tooltip(Component.translatable("citymustgrow.sheet.main_level.tip")).width(Sizing.fill()),
                ui.text(Component.translatable("citymustgrow.sheet.points", sheet.points()),
                        sheet.points() > 0 ? Tone.GOOD : Tone.MUTED).centered().width(Sizing.fill()))
                .gap(2).width(Sizing.fill(2)).height(Sizing.fill());
        Box skills = ui.column().gap(3).width(Sizing.fill());
        skills.add(ui.listHeader(ui.text(Component.translatable("citymustgrow.sheet.skills"), Tone.MUTED).width(Sizing.fill()),
                ui.text(Component.translatable("citymustgrow.sheet.level"), Tone.MUTED)));
        sheet.skills().forEach(line -> skills.add(skillRow(ui, line)));
        return ui.row(left, ui.framed(Frame.PAPER, skills).width(Sizing.fill(5)).height(Sizing.fill())).gap(4)
                .alignAcross(Align.STRETCH);
    }

    private Box skillRow(Ui ui, PlayerSheetView.SkillLine line) {
        com.devscafe.citymustgrow.ui.widget.Text name = ui.text(skillName(line.skill()), Tone.INK)
                .tooltip(Component.translatable("citymustgrow.sheet.skill." + line.skill() + ".tip"));
        name.width(Sizing.fill());
        var xp = line.span() == 0 ? Component.translatable("citymustgrow.sheet.xp.max", line.xp())
                : Component.translatable("citymustgrow.sheet.xp", line.into(), line.span());
        Box row = ui.row(name).gap(4).width(Sizing.fill()).alignAcross(Align.CENTER);
        if (line.points() > 0) {
            row.add(ui.badge(Component.literal("+" + line.points()), Tone.GOOD)
                    .tooltip(Component.translatable("citymustgrow.sheet.points", line.points())));
        }
        row.add(ui.text(Component.literal(Integer.toString(line.level())), Tone.TITLE),
                ui.gauge(() -> SheetWords.fraction(line), () -> Tone.GOOD).tooltip(xp).width(Sizing.fixed(GAUGE)));
        return row;
    }

    /** The player's own body, as the figures of the people are drawn. */
    private static Optional<com.devscafe.citymustgrow.ui.widget.Figure.Model> ownFigure() {
        return Optional.ofNullable(Minecraft.getInstance().player)
                .flatMap(player -> com.devscafe.citymustgrow.client.figure.Figures.of(player.getId(),
                        com.devscafe.citymustgrow.protocol.Face.NONE, com.devscafe.citymustgrow.protocol.Gear.NONE));
    }


    // ---- Perks (Bannerlord pairs, Warband points) -----------------------------------------------

    private Box perks(Ui ui) {
        var skills = ui.list(sheet::skills, ui.lineHeight() + 3, (line, index) -> ui.listRow(
                ui.text(skillName(line.skill()), Tone.INK).width(Sizing.fill()),
                ui.text(Component.literal(line.points() > 0 ? "+" + line.points() : Integer.toString(line.level())),
                        line.points() > 0 ? Tone.GOOD : Tone.MUTED)))
                .selected(line -> sheet.skills().indexOf(line) == skill)
                .onPick(line -> pickSkill(sheet.skills().indexOf(line)));
        skills.width(Sizing.fill(2)).height(Sizing.fill());
        return ui.row(skills, tiers(ui).width(Sizing.fill(5)).height(Sizing.fill())).gap(4).alignAcross(Align.STRETCH);
    }

    /** The picked skill's tiers, a row each, and what the picked perk does. */
    private Box tiers(Ui ui) {
        Box column = ui.column().gap(2).width(Sizing.fill());
        if (sheet.skills().isEmpty()) {
            return ui.framed(Frame.PAPER, column);
        }
        var shown = sheet.skills().get(Math.min(skill, sheet.skills().size() - 1)).skill();
        var lines = sheet.perks().stream().filter(line -> line.skill().equals(shown)).toList();
        lines.stream().mapToInt(PlayerSheetView.PerkLine::tier).distinct().sorted().forEach(tier -> {
            Box row = ui.row().gap(2).width(Sizing.fill()).alignAcross(Align.CENTER);
            var first = lines.stream().filter(line -> line.tier() == tier).findFirst().orElseThrow();
            var label = ui.text(Component.translatable("citymustgrow.sheet.tier", first.skillLevel()), Tone.MUTED);
            if (first.mainLevel() > 0) {
                label.tooltip(Component.translatable("citymustgrow.sheet.tier.master", first.mainLevel()));
            }
            row.add(label.width(Sizing.fixed(TIER_LABEL)));
            lines.stream().filter(line -> line.tier() == tier).forEach(line -> row.add(perkButton(ui, line)));
            column.add(row);
        });
        column.add(ui.rule());
        column.add(details(ui));
        return ui.framed(Frame.PAPER, column);
    }

    /** How a perk shows: a perk learned from a book (decision livros §5) as held, whatever its pair says. */
    private static Look look(PlayerSheetView.PerkLine line) {
        return com.devscafe.citymustgrow.client.reading.ReadingNotes.learned(line.id()) ? BOOK : LOOKS.get(line.state());
    }

    private Button perkButton(Ui ui, PlayerSheetView.PerkLine line) {
        var look = look(line);
        return ui.button(Component.literal(look.mark()).append(perkName(line.id())), () -> pickPerk(line.id()))
                .tooltipLines(() -> effects(line)).width(Sizing.fill());
    }

    private Box details(Ui ui) {
        Box box = ui.column().gap(1).width(Sizing.fill());
        var shown = picked();
        if (shown.isEmpty()) {
            box.add(ui.text(Component.translatable("citymustgrow.sheet.pick"), Tone.MUTED).wrap().width(Sizing.fill()));
            return box;
        }
        var line = shown.get();
        box.add(ui.row(ui.heading(perkName(line.id())).width(Sizing.fill()),
                ui.text(standing(line), look(line).tone())).width(Sizing.fill()));
        effects(line).forEach(effect -> box.add(ui.text(effect, Tone.INK).width(Sizing.fill())));
        if (line.state() == PlayerSheetView.State.OPEN) {
            box.add(ui.button(Component.translatable("citymustgrow.sheet.take"), () -> server.accept(SheetAct.take(line.id())))
                    .width(Sizing.fill()));
        }
        return box;
    }

    private Component standing(PlayerSheetView.PerkLine line) {
        if (com.devscafe.citymustgrow.client.reading.ReadingNotes.learned(line.id())) {
            return Component.translatable("citymustgrow.reading.state.book");
        }
        return switch (line.state()) {
            case TAKEN -> Component.translatable("citymustgrow.sheet.state.taken");
            case OPEN -> Component.translatable("citymustgrow.sheet.state.open");
            case EXCLUDED -> Component.translatable("citymustgrow.sheet.state.excluded");
            case LOCKED -> line.mainLevel() > sheet.mainLevel() && skillLevel(line.skill()) >= line.skillLevel()
                    ? Component.translatable("citymustgrow.sheet.needs_main", line.mainLevel())
                    : Component.translatable("citymustgrow.sheet.needs", skillName(line.skill()), line.skillLevel());
        };
    }

    private int skillLevel(String key) {
        return sheet.skills().stream().filter(line -> line.skill().equals(key)).mapToInt(PlayerSheetView.SkillLine::level)
                .findFirst().orElse(0);
    }

    private static List<Component> effects(PlayerSheetView.PerkLine line) {
        return line.bonuses().stream().map(bonus -> (Component) Component.translatable("citymustgrow.sheet.effect." + bonus.effect(),
                SheetWords.amount(bonus.unit(), bonus.value()), skillName(line.skill()))).toList();
    }

    // ---- Missions (the journal) ----------------------------------------------------------------

    private Box quests(Ui ui) {
        if (sheet.quests().isEmpty()) {
            return ui.framed(Frame.PAPER, ui.text(Component.translatable("citymustgrow.quest.journal.none"), Tone.MUTED).wrap()
                    .width(Sizing.fill()));
        }
        Function<QuestView, Tone> tone = shown -> switch (shown.state()) {
            case OFFERED, ACTIVE -> Tone.INK;
            case DONE -> Tone.GOOD;
            case FAILED -> Tone.MUTED;
        };
        var list = ui.list(sheet::quests, ui.lineHeight() + 3, (shown, index) -> ui.listRow(
                ui.text(QuestScreen.words(shown.title()), tone.apply(shown)).width(Sizing.fill())).tooltip(QuestScreen.words(shown.title())))
                .selected(shown -> sheet.quests().indexOf(shown) == quest)
                .onPick(shown -> pickQuest(sheet.quests().indexOf(shown)));
        list.width(Sizing.fill(2)).height(Sizing.fill());
        var shown = sheet.quests().get(Math.min(quest, sheet.quests().size() - 1));
        return ui.row(list, QuestScreen.details(ui, shown).width(Sizing.fill(3)).height(Sizing.fill())).gap(4)
                .alignAcross(Align.STRETCH);
    }

    // ---- Statistics ----------------------------------------------------------------------------

    private Box stats(Ui ui) {
        Box column = ui.column().gap(3).width(Sizing.fill());
        var rows = new ArrayList<Widget>();
        sheet.stats().forEach(stat -> rows.add(ui.row(
                ui.text(statName(stat.key()), Tone.INK).width(Sizing.fill()),
                ui.text(statValue(stat), Tone.TITLE)).width(Sizing.fill())));
        rows.forEach(column::add);
        return ui.framed(Frame.PAPER, column);
    }

    private static Component statName(String key) {
        return Component.translatable(SheetWords.statKey(key));
    }

    /** A statistic's value: a craft's is the rank held in it, in words. */
    private static Component statValue(PlayerSheetView.Stat stat) {
        return SheetWords.rankKey(stat).<Component>map(Component::translatable).orElseGet(() -> Component.literal(Long.toString(stat.value())));
    }

    private static Component skillName(String key) {
        return Component.translatable("citymustgrow.sheet.skill." + key.toLowerCase(Locale.ROOT));
    }

    private static Component perkName(String id) {
        return Component.translatable("citymustgrow.sheet.perk." + id);
    }
}
