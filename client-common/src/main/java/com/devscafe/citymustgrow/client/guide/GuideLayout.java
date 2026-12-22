package com.devscafe.citymustgrow.client.guide;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Lays a {@link GuideBook} out in pages (decision livros-guia): wraps every text to the page's
 * width in the reader's language, breaks pages where the next thing does not fit, never leaves a
 * heading at a page's foot, starts a section on a new page only when little of the page in hand is
 * left, and writes the contents page. Pure: the game's font is only a
 * {@link Measure}, so the same code lays the book out in a test and in the headless preview.
 */
public final class GuideLayout {

    /** How wide a run of text is, in pixels. */
    public interface Measure {
        int width(String text);
    }

    /** A page's inner size and the height of a line of text. */
    public record Metrics(int pageWidth, int pageHeight, int lineHeight) {
        public Metrics {
            if (pageWidth < 60 || pageHeight < 60 || lineHeight <= 0) {
                throw new IllegalArgumentException("a page needs room: " + pageWidth + "x" + pageHeight);
            }
        }
    }

    /** What a text says by its colour. */
    public enum Ink { TITLE, INK, MUTED, LINK, GOOD, ALARM }

    /** The flat boxes a page draws under its words. */
    public enum Shade { RULE, HEADER, SLOT, TIP, WARNING, NOTE }

    /** One thing drawn on a page, placed from the page's top left. */
    public sealed interface Mark {
        int x();

        int y();
    }

    /** @param link where a click on it leads ({@code chapter} or {@code chapter/section}), or empty */
    public record Words(int x, int y, String text, Ink ink, String link) implements Mark {
    }

    public record Bar(int x, int y, int width, int height, Shade shade) implements Mark {
    }

    public record Stack(int x, int y, GuideBook.Icon icon) implements Mark {
    }

    public record Picture(int x, int y, int width, int height, String texture) implements Mark {
    }

    /** @param chapter the chapter it belongs to (empty: the contents) */
    public record Page(String chapter, List<Mark> marks) {
    }

    /**
     * @param anchors     the page each chapter and each {@code chapter/section} starts on
     * @param brokenLinks links to nowhere
     * @param missing     facts the texts name that the book does not give
     */
    public record Laid(List<Page> pages, Map<String, Integer> anchors, List<String> brokenLinks, List<String> missing) {
        public int spreads() {
            return (pages.size() + 1) / 2;
        }
    }

    public static final int SLOT = 18;
    private static final Pattern INLINE = Pattern.compile("\\[([^\\]]+)\\]\\(([^)]+)\\)|\\*([^*]+)\\*");
    private static final Pattern FACT = Pattern.compile("\\{([a-z0-9_.]+)\\}");

    private record Token(String text, Ink ink, String link, boolean spaced, boolean newline) {
    }

    /** @param anchor a section starts here (nothing drawn): its name, or empty */
    private record Chunk(int height, List<Mark> marks, boolean keep, String anchor) {
        Chunk(int height, List<Mark> marks, boolean keep) {
            this(height, marks, keep, "");
        }
    }

    /** A section starts on the page in hand while this share of it is still free; lower down it takes the next. */
    private static final double SECTION_ROOM = 0.45;
    private static final int SECTION_GAP = 5;

    private final GuideBook book;
    private final UnaryOperator<String> words;
    private final Measure measure;
    private final Metrics metrics;
    private final List<String> missing = new ArrayList<>();
    private final List<String> links = new ArrayList<>();

    private GuideLayout(GuideBook book, UnaryOperator<String> words, Measure measure, Metrics metrics) {
        this.book = book;
        this.words = words;
        this.measure = measure;
        this.metrics = metrics;
    }

    /** Lays the book out; {@code words} gives a key's words in the reader's language (the key itself when it has none). */
    public static Laid lay(GuideBook book, UnaryOperator<String> words, Measure measure, Metrics metrics) {
        return new GuideLayout(book, words, measure, metrics).lay();
    }

    /** A text's words with the book's facts written in. */
    public static String filled(String text, Map<String, String> facts, List<String> missing) {
        var matcher = FACT.matcher(text);
        var out = new StringBuilder();
        while (matcher.find()) {
            var fact = facts.get(matcher.group(1));
            if (fact == null) {
                missing.add(matcher.group(1));
            }
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(fact == null ? "?" : fact));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** The names of the facts a text asks for. */
    public static List<String> factsNamed(String text) {
        var named = new ArrayList<String>();
        var matcher = FACT.matcher(text);
        while (matcher.find()) {
            named.add(matcher.group(1));
        }
        return named;
    }

    private String say(String key) {
        return filled(words.apply(key), book.facts(), missing);
    }

    private Laid lay() {
        var anchors = new LinkedHashMap<String, Integer>();
        // The contents first with no numbers, to know how many pages they take; then the chapters;
        // then the contents again with the pages the chapters fell on.
        int front = paginate("", contents(anchors), 0, null).size();
        var pages = new ArrayList<Page>();
        for (var chapter : book.chapters()) {
            var chunks = new ArrayList<Chunk>();
            chunks.add(chapterTitle(say(chapter.title())));
            anchors.put(chapter.id(), front + pages.size());
            for (var section : chapter.sections()) {
                // Where the section starts: the page is known once the chunks before it are placed.
                chunks.add(new Chunk(0, List.of(), false, chapter.id() + "/" + section.id()));
                for (int index = 0; index < section.elements().size(); index++) {
                    var made = chunks(section.elements().get(index));
                    // The words that lead into a recipe stay with it.
                    if (section.elements().get(index) instanceof GuideBook.Paragraph && index + 1 < section.elements().size()
                            && section.elements().get(index + 1) instanceof GuideBook.Recipe && !made.isEmpty()) {
                        var last = made.remove(made.size() - 1);
                        made.add(new Chunk(last.height(), last.marks(), true));
                    }
                    chunks.addAll(made);
                }
            }
            pages.addAll(paginate(chapter.id(), chunks, front + pages.size(), anchors));
        }
        var all = new ArrayList<>(paginate("", contents(anchors), 0, null));
        all.addAll(pages);
        var broken = new ArrayList<String>();
        for (var link : links) {
            if (!anchors.containsKey(link) && !broken.contains(link)) {
                broken.add(link);
            }
        }
        return new Laid(List.copyOf(all), java.util.Collections.unmodifiableMap(anchors), broken,
                List.copyOf(new java.util.TreeSet<>(missing)));
    }

    private List<Page> paginate(String chapter, List<Chunk> chunks, int first, Map<String, Integer> anchors) {
        var pages = new ArrayList<Page>();
        var marks = new ArrayList<Mark>();
        int y = 0;
        // Whether the page in hand has anything but a chapter's title on it.
        boolean written = false;
        for (int index = 0; index < chunks.size(); index++) {
            var chunk = chunks.get(index);
            if (!chunk.anchor().isEmpty()) {
                if (written && y > metrics.pageHeight() * (1 - SECTION_ROOM)) {
                    pages.add(new Page(chapter, List.copyOf(marks)));
                    marks.clear();
                    y = 0;
                    written = false;
                } else if (written) {
                    y += SECTION_GAP;
                }
                anchors.put(chunk.anchor(), first + pages.size());
                continue;
            }
            int needed = chunk.height();
            for (int next = index; chunks.get(next).keep() && next + 1 < chunks.size(); next++) {
                needed += chunks.get(next + 1).height();
            }
            if (y > 0 && y + Math.min(needed, metrics.pageHeight()) > metrics.pageHeight()) {
                pages.add(new Page(chapter, List.copyOf(marks)));
                marks.clear();
                y = 0;
            }
            for (var mark : chunk.marks()) {
                marks.add(moved(mark, y));
            }
            y += chunk.height();
            written |= index > 0 || anchors == null;
        }
        if (!marks.isEmpty() || pages.isEmpty()) {
            pages.add(new Page(chapter, List.copyOf(marks)));
        }
        return pages;
    }

    private static Mark moved(Mark mark, int dy) {
        return switch (mark) {
            case Words words -> new Words(words.x(), words.y() + dy, words.text(), words.ink(), words.link());
            case Bar bar -> new Bar(bar.x(), bar.y() + dy, bar.width(), bar.height(), bar.shade());
            case Stack stack -> new Stack(stack.x(), stack.y() + dy, stack.icon());
            case Picture picture -> new Picture(picture.x(), picture.y() + dy, picture.width(), picture.height(), picture.texture());
        };
    }

    // ---- the contents and the titles ------------------------------------------------------------

    private List<Chunk> contents(Map<String, Integer> anchors) {
        int width = metrics.pageWidth();
        int line = metrics.lineHeight();
        var chunks = new ArrayList<Chunk>();
        var title = new ArrayList<Mark>();
        int y = 6;
        for (var each : wrap(tokens(say(book.title()), Ink.TITLE), width)) {
            y = centred(title, each, y, width) + line;
        }
        if (!book.subtitle().isEmpty()) {
            y += 2;
            for (var each : wrap(tokens(say(book.subtitle()), Ink.MUTED), width)) {
                y = centred(title, each, y, width) + line;
            }
        }
        title.add(new Bar(width / 6, y + 3, width - width / 3, 1, Shade.RULE));
        chunks.add(new Chunk(y + 10, title, true));
        int number = 0;
        for (var chapter : book.chapters()) {
            number++;
            var page = anchors.get(chapter.id());
            String at = page == null ? "" : String.valueOf(page + 1);
            int room = width - measure.width(at) - 6;
            var lines = wrap(tokens(number + ". " + say(chapter.title()), Ink.LINK), room);
            var marks = new ArrayList<Mark>();
            int row = 0;
            for (var each : lines) {
                place(marks, each, 0, row, chapter.id());
                row += line;
            }
            marks.add(new Words(width - measure.width(at), row - line, at, Ink.MUTED, chapter.id()));
            chunks.add(new Chunk(row + 3, marks, false));
        }
        return chunks;
    }

    private Chunk chapterTitle(String title) {
        int width = metrics.pageWidth();
        var marks = new ArrayList<Mark>();
        int y = 2;
        for (var each : wrap(tokens(title, Ink.TITLE), width)) {
            y = centred(marks, each, y, width) + metrics.lineHeight();
        }
        marks.add(new Bar(0, y + 1, width, 1, Shade.RULE));
        marks.add(new Bar(width / 4, y + 3, width - width / 2, 1, Shade.RULE));
        return new Chunk(y + 9, marks, true);
    }

    // ---- the elements ---------------------------------------------------------------------------

    private List<Chunk> chunks(GuideBook.Element element) {
        int width = metrics.pageWidth();
        int line = metrics.lineHeight();
        var chunks = new ArrayList<Chunk>();
        switch (element) {
            case GuideBook.Heading heading -> {
                var marks = new ArrayList<Mark>();
                int y = 3;
                for (var each : wrap(tokens(say(heading.text()), Ink.TITLE), width)) {
                    place(marks, each, 0, y, "");
                    y += line;
                }
                marks.add(new Bar(0, y, width, 1, Shade.RULE));
                chunks.add(new Chunk(y + 4, marks, true));
            }
            case GuideBook.Paragraph paragraph -> {
                var lines = wrap(tokens(say(paragraph.text()), Ink.INK), width);
                for (int index = 0; index < lines.size(); index++) {
                    var marks = new ArrayList<Mark>();
                    place(marks, lines.get(index), 0, 0, "");
                    boolean last = index == lines.size() - 1;
                    // No line alone at a page's foot or head: the first holds to the second, the one before last to the last.
                    boolean keep = lines.size() > 1 && (index == 0 || index == lines.size() - 2);
                    chunks.add(new Chunk(last ? line + 4 : line, marks, keep));
                }
            }
            case GuideBook.Items items -> {
                var marks = new ArrayList<Mark>();
                int perRow = Math.max(1, width / (SLOT + 2));
                int y = 1;
                for (int from = 0; from < items.items().size(); from += perRow) {
                    int count = Math.min(perRow, items.items().size() - from);
                    int x = (width - count * (SLOT + 2) + 2) / 2;
                    for (int index = 0; index < count; index++) {
                        slot(marks, x + index * (SLOT + 2), y, items.items().get(from + index));
                    }
                    y += SLOT + 2;
                }
                if (!items.caption().isEmpty()) {
                    for (var each : wrap(tokens(say(items.caption()), Ink.MUTED), width)) {
                        y = centred(marks, each, y + 1, width) + line - 1;
                    }
                }
                chunks.add(new Chunk(y + 5, marks, false));
            }
            case GuideBook.Recipe recipe -> {
                var marks = new ArrayList<Mark>();
                String arrow = recipe.shapeless() ? "+" : "->";
                if (recipe.shapeless()) {
                    // What goes in, in a row, then what comes out and its name.
                    int x = 0;
                    int y = 1;
                    int top = 1;
                    for (var cell : recipe.grid()) {
                        if (!cell.none()) {
                            slot(marks, x, top, cell);
                            x += SLOT;
                        }
                    }
                    int out = 6 + measure.width("->") + SLOT;
                    if (x + out > width) {
                        // A narrow page: what comes out goes on a row of its own.
                        x = 0;
                        top += SLOT + 2;
                    }
                    marks.add(new Words(x + 3, top + (SLOT - line) / 2 + 1, "->", Ink.MUTED, ""));
                    x += out - SLOT;
                    slot(marks, x, top, recipe.result());
                    x += SLOT + 4;
                    y = top;
                    if (width - x < 84) {
                        // Too little room beside a long row: the name goes under it.
                        x = 2;
                        y = top + SLOT + 2;
                    }
                    var lines = recipe.label().isEmpty() ? List.<List<Token>>of() : wrap(tokens(say(recipe.label()), Ink.INK), width - x);
                    y += lines.size() == 1 && y == top ? (SLOT - line) / 2 + 1 : 0;
                    for (var each : lines) {
                        place(marks, each, x, y, "");
                        y += line;
                    }
                    chunks.add(new Chunk(Math.max(top + SLOT + 3, y + 3), marks, false));
                    break;
                }
                int total = 3 * SLOT + 10 + measure.width(arrow) + 10 + SLOT;
                int x = Math.max(0, (width - total) / 2);
                for (int cell = 0; cell < 9; cell++) {
                    slot(marks, x + (cell % 3) * SLOT, 1 + (cell / 3) * SLOT, recipe.grid().get(cell));
                }
                marks.add(new Words(x + 3 * SLOT + 10, 1 + SLOT + (SLOT - line) / 2 + 1, arrow, Ink.MUTED, ""));
                slot(marks, x + total - SLOT, 1 + SLOT, recipe.result());
                int y = 3 * SLOT + 3;
                if (!recipe.label().isEmpty()) {
                    for (var each : wrap(tokens(say(recipe.label()), Ink.MUTED), width)) {
                        y = centred(marks, each, y, width) + line;
                    }
                }
                chunks.add(new Chunk(y + 4, marks, false));
            }
            case GuideBook.Steps steps -> {
                int number = 0;
                for (var step : steps.steps()) {
                    number++;
                    var marks = new ArrayList<Mark>();
                    String label = number + ".";
                    marks.add(new Words(0, 5, label, Ink.TITLE, ""));
                    int indent = 14;
                    if (!step.hold().none()) {
                        slot(marks, indent, 0, step.hold());
                        indent += SLOT + 4;
                    }
                    var lines = wrap(tokens(say(step.text()), Ink.INK), width - indent);
                    int y = lines.size() == 1 ? 5 : 0;
                    for (var each : lines) {
                        place(marks, each, indent, y, "");
                        y += line;
                    }
                    chunks.add(new Chunk(Math.max(y, SLOT) + 4, marks, false));
                }
            }
            case GuideBook.Table table -> {
                int sum = 0;
                for (int share : table.widths()) {
                    sum += share;
                }
                int[] left = new int[table.widths().size() + 1];
                for (int column = 0; column < table.widths().size(); column++) {
                    left[column + 1] = left[column] + width * table.widths().get(column) / sum;
                }
                chunks.add(row(table.header(), left, Ink.TITLE, true));
                for (var cells : table.rows()) {
                    chunks.add(row(cells, left, Ink.INK, false));
                }
                chunks.add(new Chunk(5, List.of(), false));
            }
            case GuideBook.Callout callout -> {
                var marks = new ArrayList<Mark>();
                var lines = wrap(tokens(say(callout.text()), Ink.INK), width - 12);
                int height = lines.size() * line + 7;
                Shade shade = switch (callout.kind()) {
                    case "tip" -> Shade.TIP;
                    case "warning" -> Shade.WARNING;
                    default -> Shade.NOTE;
                };
                marks.add(new Bar(0, 0, width, height, shade));
                int y = 4;
                for (var each : lines) {
                    place(marks, each, 8, y, "");
                    y += line;
                }
                chunks.add(new Chunk(height + 5, marks, false));
            }
            case GuideBook.Image image -> {
                var marks = new ArrayList<Mark>();
                int w = Math.min(width, image.width());
                int h = image.height() * w / Math.max(1, image.width());
                marks.add(new Picture((width - w) / 2, 1, w, h, image.texture()));
                int y = h + 3;
                if (!image.caption().isEmpty()) {
                    for (var each : wrap(tokens(say(image.caption()), Ink.MUTED), width)) {
                        y = centred(marks, each, y, width) + line;
                    }
                }
                chunks.add(new Chunk(y + 4, marks, false));
            }
        }
        return chunks;
    }

    private Chunk row(List<String> cells, int[] left, Ink ink, boolean header) {
        int line = metrics.lineHeight();
        var marks = new ArrayList<Mark>();
        int tallest = line;
        var laid = new ArrayList<Mark>();
        for (int column = 0; column < cells.size(); column++) {
            int room = left[column + 1] - left[column] - 4;
            int y = 2;
            for (var each : wrap(tokens(say(cells.get(column)), ink), room)) {
                place(laid, each, left[column] + 2, y, "");
                y += line;
            }
            tallest = Math.max(tallest, y - 2);
        }
        if (header) {
            marks.add(new Bar(0, 0, left[left.length - 1], tallest + 3, Shade.HEADER));
        }
        marks.addAll(laid);
        marks.add(new Bar(0, tallest + 3, left[left.length - 1], 1, Shade.RULE));
        return new Chunk(tallest + 4, marks, header);
    }

    private static void slot(List<Mark> marks, int x, int y, GuideBook.Icon icon) {
        marks.add(new Bar(x, y, SLOT, SLOT, Shade.SLOT));
        if (!icon.none()) {
            marks.add(new Stack(x + 1, y + 1, icon));
        }
    }

    // ---- words ----------------------------------------------------------------------------------

    private List<Token> tokens(String text, Ink plain) {
        var tokens = new ArrayList<Token>();
        var matcher = INLINE.matcher(text);
        int at = 0;
        while (matcher.find()) {
            split(tokens, text.substring(at, matcher.start()), plain, "");
            if (matcher.group(1) != null) {
                links.add(matcher.group(2));
                split(tokens, matcher.group(1), Ink.LINK, matcher.group(2));
            } else {
                split(tokens, matcher.group(3), Ink.TITLE, "");
            }
            at = matcher.end();
        }
        split(tokens, text.substring(at), plain, "");
        return tokens;
    }

    private static void split(List<Token> tokens, String text, Ink ink, String link) {
        boolean spaced = false;
        boolean newline = false;
        var word = new StringBuilder();
        for (int index = 0; index <= text.length(); index++) {
            char letter = index < text.length() ? text.charAt(index) : ' ';
            if (letter == ' ' || letter == '\n') {
                if (word.length() > 0) {
                    tokens.add(new Token(word.toString(), ink, link, spaced, newline));
                    word.setLength(0);
                    newline = false;
                    spaced = false;
                }
                if (index < text.length()) {
                    spaced = true;
                    newline |= letter == '\n';
                }
            } else {
                word.append(letter);
            }
        }
        if (spaced || newline) {
            // A trailing space belongs to what follows: an empty token carries it.
            tokens.add(new Token("", ink, link, spaced, newline));
        }
    }

    /** Greedy wrap: a line breaks only before a token that had a space before it. */
    private List<List<Token>> wrap(List<Token> tokens, int width) {
        var lines = new ArrayList<List<Token>>();
        var line = new ArrayList<Token>();
        int used = 0;
        int space = measure.width(" ");
        boolean pendingSpace = false;
        boolean pendingBreak = false;
        for (int index = 0; index < tokens.size(); index++) {
            var token = tokens.get(index);
            boolean spaced = token.spaced() || pendingSpace;
            boolean broken = token.newline() || pendingBreak;
            if (token.text().isEmpty()) {
                pendingSpace = spaced;
                pendingBreak = broken;
                continue;
            }
            pendingSpace = false;
            pendingBreak = false;
            String text = token.text();
            int wide = measure.width(text);
            // What is written against this word with no space (a quote, a comma after a link) goes with it.
            int group = wide;
            for (int next = index + 1; next < tokens.size(); next++) {
                var glued = tokens.get(next);
                if (glued.spaced() || glued.newline() || (glued.text().isEmpty())) {
                    break;
                }
                group += measure.width(glued.text());
            }
            if (!line.isEmpty() && (broken || (spaced && used + space + Math.min(group, width) > width))) {
                lines.add(line);
                line = new ArrayList<>();
                used = 0;
            }
            // A word wider than the page (a long compound in a narrow column) is cut where it must be.
            while (line.isEmpty() && wide > width && text.length() > 1) {
                int fits = 1;
                while (fits < text.length() - 1 && measure.width(text.substring(0, fits + 1)) <= width) {
                    fits++;
                }
                lines.add(new ArrayList<>(List.of(new Token(text.substring(0, fits), token.ink(), token.link(), false, false))));
                text = text.substring(fits);
                wide = measure.width(text);
            }
            boolean gap = spaced && !line.isEmpty();
            line.add(new Token(text, token.ink(), token.link(), gap, false));
            used += (gap ? space : 0) + wide;
        }
        if (!line.isEmpty()) {
            lines.add(line);
        }
        return lines;
    }

    private int width(List<Token> line) {
        int wide = 0;
        for (var token : line) {
            wide += (token.spaced() ? measure.width(" ") : 0) + measure.width(token.text());
        }
        return wide;
    }

    private int centred(List<Mark> marks, List<Token> line, int y, int width) {
        place(marks, line, Math.max(0, (width - width(line)) / 2), y, "");
        return y;
    }

    /** Writes a line as runs of one ink and one link; {@code link} leads every run that has none of its own. */
    private void place(List<Mark> marks, List<Token> line, int x, int y, String link) {
        var run = new StringBuilder();
        int runX = x;
        int at = x;
        Token of = null;
        for (var token : line) {
            boolean same = of != null && of.ink() == token.ink() && of.link().equals(token.link());
            if (!same && of != null) {
                marks.add(new Words(runX, y, run.toString(), of.ink(), of.link().isEmpty() ? link : of.link()));
                run.setLength(0);
            }
            if (token.spaced()) {
                at += measure.width(" ");
                if (same) {
                    run.append(' ');
                }
            }
            if (run.length() == 0) {
                runX = at;
            }
            run.append(token.text());
            at += measure.width(token.text());
            of = token;
        }
        if (of != null) {
            marks.add(new Words(runX, y, run.toString(), of.ink(), of.link().isEmpty() ? link : of.link()));
        }
    }
}
