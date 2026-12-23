package com.devscafe.citymustgrow.client.guide;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.render.GuiCanvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import org.lwjgl.glfw.GLFW;

/**
 * A guide book open on the screen (decision livros-guia): two pages side by side in the kit's
 * parchment, turned with the buttons at the foot, the wheel, the arrows or the page keys; the
 * contents and every link lead to their page and "back" returns from it. The pages come from
 * {@link GuideLayout}, laid out again for the window's size (so any GUI scale and any language
 * fit); the page left is remembered ({@link GuideBooks#leave}).
 */
public final class GuideScreen extends KitScreen {

    private static final int OUTER = 10;
    private static final int PAGE_PAD = 9;
    private static final int GUTTER = 6;
    private static final int FOOT = 16;
    private static final int LINE = 10;

    private final GuideBook book;
    private int spread;
    private final Deque<Integer> history = new ArrayDeque<>();
    private GuideLayout.Laid laid;

    public GuideScreen(GuideBook book, int spread) {
        super(Component.translatable(book.title()));
        this.book = book;
        this.spread = spread;
    }

    @Override
    protected int maxWidth() {
        return 404;
    }

    @Override
    protected int maxHeight() {
        return 236;
    }

    /** The inner size of one page in a window of this size. */
    public static GuideLayout.Metrics metrics(int windowWidth, int windowHeight) {
        int page = (windowWidth - 2 * OUTER - GUTTER) / 2 - 2 * PAGE_PAD;
        return new GuideLayout.Metrics(Math.max(60, page), Math.max(60, windowHeight - 2 * OUTER - 2 * PAGE_PAD - FOOT), LINE);
    }

    @Override
    protected Widget build(Ui ui) {
        var box = windowBox();
        laid = GuideLayout.lay(book, GuideBooks::words, text -> font.width(text), metrics(box.width(), box.height()));
        spread = Math.clamp(spread, 0, Math.max(0, laid.spreads() - 1));
        return new Spread(ui);
    }

    public GuideLayout.Laid laid() {
        return laid;
    }

    public int spread() {
        return spread;
    }

    /** Turns to a spread, remembering where the reader was when {@code remember} (a link, the contents). */
    public void turnTo(int to, boolean remember) {
        int next = Math.clamp(to, 0, Math.max(0, laid.spreads() - 1));
        if (next != spread) {
            if (remember) {
                history.push(spread);
            }
            spread = next;
        }
    }

    /** Follows a link to a chapter or a section; nothing for one that leads nowhere. */
    public void follow(String link) {
        var page = laid.anchors().get(link);
        if (page != null) {
            turnTo(page / 2, true);
        }
    }

    public void back() {
        if (!history.isEmpty()) {
            spread = Math.clamp(history.pop(), 0, Math.max(0, laid.spreads() - 1));
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        switch (event.key()) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_D -> turnTo(spread + 1, false);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP, GLFW.GLFW_KEY_A -> turnTo(spread - 1, false);
            case GLFW.GLFW_KEY_HOME -> turnTo(0, true);
            case GLFW.GLFW_KEY_END -> turnTo(laid.spreads() - 1, true);
            case GLFW.GLFW_KEY_BACKSPACE -> back();
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    @Override
    public void removed() {
        GuideBooks.leave(book.id(), spread);
        super.removed();
    }

    /** An item as the book names it: its id, and the look its components give it. */
    static ItemStack stack(GuideBook.Icon icon) {
        var id = Identifier.tryParse(icon.item());
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return ItemStack.EMPTY;
        }
        var stack = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
        if (!icon.model().isEmpty() || icon.tint() >= 0) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), icon.model(),
                    icon.tint() >= 0 ? List.of(0xFF000000 | icon.tint()) : List.of()));
        }
        return stack;
    }

    /** The open book: the window, its two pages, the foot with the buttons and the page numbers. */
    private final class Spread extends Widget {

        private record Zone(Rect box, Runnable press, List<Component> tooltip) {
        }

        private final List<Zone> zones = new ArrayList<>();

        Spread(Ui ui) {
            super(ui);
        }

        private Rect page(int side) {
            var box = bounds();
            int width = (box.width() - 2 * OUTER - GUTTER) / 2;
            return new Rect(box.x() + OUTER + side * (width + GUTTER), box.y() + OUTER, width, box.height() - 2 * OUTER);
        }

        @Override
        protected void drawSelf(Canvas canvas, Pointer pointer) {
            zones.clear();
            var theme = ui.theme();
            canvas.frame(Frame.WINDOW, bounds());
            for (int side = 0; side < 2; side++) {
                var paper = page(side);
                canvas.frame(Frame.PAPER, paper);
                int index = spread * 2 + side;
                if (index < laid.pages().size()) {
                    drawPage(canvas, pointer, laid.pages().get(index), paper.x() + PAGE_PAD, paper.y() + PAGE_PAD);
                    String number = String.valueOf(index + 1);
                    canvas.text(Component.literal(number), paper.x() + (paper.width() - ui.font().width(number)) / 2,
                            paper.bottom() - PAGE_PAD - 6, Tone.MUTED);
                }
            }
            // The spine between the pages.
            var left = page(0);
            canvas.fill(new Rect(left.right() + GUTTER / 2 - 1, left.y() + 2, 2, left.height() - 4), theme.rule());
            int foot = left.bottom() - PAGE_PAD - 9;
            button(canvas, pointer, left.x() + PAGE_PAD, foot, "<", spread > 0, () -> turnTo(spread - 1, false), "citymustgrow.guide_book.previous");
            button(canvas, pointer, left.x() + PAGE_PAD + 16, foot, "\u2261", spread > 0, () -> turnTo(0, true), "citymustgrow.guide_book.contents");
            button(canvas, pointer, left.x() + PAGE_PAD + 32, foot, "\u21B6", !history.isEmpty(), GuideScreen.this::back, "citymustgrow.guide_book.back");
            var right = page(1);
            button(canvas, pointer, right.right() - PAGE_PAD - 13, foot, ">", spread < laid.spreads() - 1, () -> turnTo(spread + 1, false),
                    "citymustgrow.guide_book.next");
        }

        private void button(Canvas canvas, Pointer pointer, int x, int y, String label, boolean enabled, Runnable press, String tooltip) {
            var box = new Rect(x, y, 13, 13);
            boolean over = box.contains(pointer.x(), pointer.y());
            canvas.frame(!enabled ? Frame.BUTTON_DISABLED : over ? (pointer.held() ? Frame.BUTTON_PRESSED : Frame.BUTTON_HOVER) : Frame.BUTTON, box);
            canvas.text(Component.literal(label), x + (13 - ui.font().width(label)) / 2 + 1, y + 3, Tone.ON_WOOD);
            if (enabled) {
                zones.add(new Zone(box, press, List.of(Component.translatable(tooltip))));
            }
            if (over) {
                canvas.tooltip(Component.translatable(tooltip), (int) pointer.x(), (int) pointer.y());
            }
        }

        private void drawPage(Canvas canvas, Pointer pointer, GuideLayout.Page page, int x0, int y0) {
            var theme = ui.theme();
            for (var mark : page.marks()) {
                switch (mark) {
                    case GuideLayout.Bar bar -> {
                        var box = new Rect(x0 + bar.x(), y0 + bar.y(), bar.width(), bar.height());
                        switch (bar.shade()) {
                            case RULE -> canvas.fill(box, theme.rule());
                            case HEADER -> canvas.fill(box, theme.hover());
                            case SLOT -> canvas.frame(Frame.SLOT, box);
                            case TIP, WARNING, NOTE -> {
                                canvas.frame(Frame.INSET, box);
                                Tone tone = bar.shade() == GuideLayout.Shade.TIP ? Tone.GOOD
                                        : bar.shade() == GuideLayout.Shade.WARNING ? Tone.ALARM : Tone.ACCENT;
                                canvas.fill(new Rect(box.x() + 2, box.y() + 2, 2, box.height() - 4), theme.color(tone));
                            }
                        }
                    }
                    case GuideLayout.Words words -> {
                        boolean link = !words.link().isEmpty();
                        int wide = ui.font().width(words.text());
                        var box = new Rect(x0 + words.x(), y0 + words.y() - 1, wide, LINE);
                        boolean over = link && box.contains(pointer.x(), pointer.y());
                        var line = Component.literal(words.text());
                        if (words.ink() == GuideLayout.Ink.LINK) {
                            line = line.withStyle(Style.EMPTY.withUnderlined(true));
                        }
                        canvas.text(line, x0 + words.x(), y0 + words.y(), over ? Tone.ALARM : tone(words.ink()));
                        if (link) {
                            zones.add(new Zone(box, () -> follow(words.link()), List.of()));
                        }
                    }
                    case GuideLayout.Stack stack -> {
                        var shown = stack(stack.icon());
                        canvas.item(shown, x0 + stack.x(), y0 + stack.y());
                        if (!shown.isEmpty() && new Rect(x0 + stack.x(), y0 + stack.y(), 16, 16).contains(pointer.x(), pointer.y())) {
                            canvas.tooltip(shown.getHoverName(), (int) pointer.x(), (int) pointer.y());
                        }
                    }
                    case GuideLayout.Picture picture -> {
                        var texture = Identifier.tryParse(picture.texture());
                        if (texture != null && canvas instanceof GuiCanvas gui) {
                            gui.graphics().blit(RenderPipelines.GUI_TEXTURED, texture, x0 + picture.x(), y0 + picture.y(), 0f, 0f,
                                    picture.width(), picture.height(), picture.width(), picture.height());
                        }
                    }
                }
            }
        }

        private static Tone tone(GuideLayout.Ink ink) {
            return switch (ink) {
                case TITLE -> Tone.TITLE;
                case INK -> Tone.INK;
                case MUTED -> Tone.MUTED;
                case LINK -> Tone.ACCENT;
                case GOOD -> Tone.GOOD;
                case ALARM -> Tone.ALARM;
            };
        }

        @Override
        public boolean click(double x, double y, int button) {
            for (var zone : zones) {
                if (zone.box().contains(x, y)) {
                    zone.press().run();
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean scroll(double x, double y, double amount) {
            turnTo(spread + (amount < 0 ? 1 : -1), false);
            return true;
        }
    }
}
