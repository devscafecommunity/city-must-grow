package com.devscafe.citymustgrow.client.village;

import com.devscafe.citymustgrow.protocol.ChroniclePage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

/**
 * Words the chronicle's pages in the player's language (decision {@code lore-e-cronicas.md}): a
 * heading ("Day 23:") and the page's phrases, each fact worded by its kind (names listed "A, B and
 * C", foes counted "nine zombies", a level by its name, how someone died), then wrapped to the
 * page's width. Pure over a {@link Words} so tests read the shipped language files.
 */
public final class ChronicleProse {

    /** A language: whether it has a key, and a key worded with its arguments. */
    public interface Words {

        boolean has(String key);

        String word(String key, Object... args);

        /** The game's current language. */
        static Words game() {
            return new Words() {
                @Override
                public boolean has(String key) {
                    return net.minecraft.locale.Language.getInstance().has(key);
                }

                @Override
                public String word(String key, Object... args) {
                    return net.minecraft.network.chat.Component.translatable(key, args).getString();
                }
            };
        }
    }

    public static final String HEADING_ONE = "citymustgrow.day.heading.one";
    public static final String HEADING_MANY = "citymustgrow.day.heading.many";
    public static final String COUNT = "citymustgrow.day.count";
    public static final String LIST_TWO = "citymustgrow.list.two";
    public static final String LIST_LAST = "citymustgrow.list.last";
    public static final String LIST_MORE = "citymustgrow.list.more";
    public static final String CAUSE = "citymustgrow.cause.";
    public static final String FOE = "citymustgrow.foe.";

    /** How each kind of fact is worded. */
    private static final Map<ChroniclePage.Arg.Kind, BiFunction<Words, ChroniclePage.Arg, String>> KINDS = Map.of(
            ChroniclePage.Arg.Kind.NUMBER, (words, arg) -> Long.toString(arg.number(0)),
            ChroniclePage.Arg.Kind.LEVEL, (words, arg) -> level(words, arg.number(0)),
            ChroniclePage.Arg.Kind.NAMES, (words, arg) -> list(words, arg.words(), arg.number(0)),
            ChroniclePage.Arg.Kind.FOES, ChronicleProse::foes,
            ChroniclePage.Arg.Kind.CAUSE, (words, arg) -> cause(words, arg.words().isEmpty() ? "" : arg.words().getFirst()));

    private ChronicleProse() {
    }

    /** The page's heading: the day, or the days folded into it (the first day is day 1). */
    public static String heading(Words words, ChroniclePage page) {
        return page.folded() ? words.word(HEADING_MANY, page.from() + 1, page.to() + 1) : words.word(HEADING_ONE, page.from() + 1);
    }

    /** The page's phrases as one paragraph. */
    public static String text(Words words, ChroniclePage page) {
        var sentences = page.phrases().stream().map(phrase -> sentence(words, phrase)).filter(s -> !s.isBlank()).toList();
        return String.join(" ", sentences);
    }

    static String sentence(Words words, ChroniclePage.Phrase phrase) {
        var args = phrase.args().stream().map(arg -> KINDS.get(arg.kind()).apply(words, arg)).toArray();
        if (!words.has(phrase.key())) {
            return pretty(phrase.key().substring(phrase.key().lastIndexOf('.') + 1)) + (args.length > 0 ? " (" + args[0] + ")." : ".");
        }
        var said = words.word(phrase.key(), args).strip();
        if (said.isEmpty()) {
            return said;
        }
        var capital = said.substring(0, 1).toUpperCase(Locale.ROOT) + said.substring(1);
        return ".!?".indexOf(capital.charAt(capital.length() - 1)) >= 0 ? capital : capital + ".";
    }

    /** "A", "A and B", "A, B and C", "A, B and 3 others". */
    static String list(Words words, List<String> names, long others) {
        if (names.isEmpty()) {
            return Long.toString(others);
        }
        if (others > 0) {
            return words.word(LIST_MORE, String.join(", ", names), others);
        }
        if (names.size() == 1) {
            return names.getFirst();
        }
        var head = String.join(", ", names.subList(0, names.size() - 1));
        return words.word(names.size() == 2 ? LIST_TWO : LIST_LAST, head, names.getLast());
    }

    /** "a zombie", "nine zombies and two skeletons". */
    static String foes(Words words, ChroniclePage.Arg arg) {
        var each = new ArrayList<String>();
        for (int i = 0; i < arg.words().size(); i++) {
            long count = arg.number(i);
            var foe = arg.words().get(i);
            each.add(count == 1 ? foe(words, foe, "one") : words.word(COUNT, count, foe(words, foe, "many")));
        }
        return list(words, each, 0);
    }

    /** A foe's name, one ({@code "a zombie"}) or many ({@code "zombies"}); a foe with no words of ours by its own name. */
    static String foe(Words words, String id, String form) {
        int colon = id.indexOf(':');
        var namespace = colon > 0 ? id.substring(0, colon) : "minecraft";
        var path = id.substring(colon + 1);
        // WAVE1-BANDIDOS: bandits come in by their id like any foe; their words go in the lang files
        // (citymustgrow.foe.<path>.one|many) when feat/bandidos lands.
        var ours = FOE + path.replace('/', '.') + "." + form;
        if (words.has(ours)) {
            return words.word(ours);
        }
        var entity = "entity." + namespace + "." + path.replace('/', '.');
        return lower(words.has(entity) ? words.word(entity) : pretty(path));
    }

    /** How someone died: "at the hands of zombies", "in a fall". */
    static String cause(Words words, String cause) {
        if (cause.indexOf(':') > 0) {
            return words.word(CAUSE + "foe", foe(words, cause, "many"));
        }
        return words.word(words.has(CAUSE + cause) ? CAUSE + cause : CAUSE + "misfortune");
    }

    /** A level by its name, in the run of a sentence: "town", "walled town". */
    static String level(Words words, long level) {
        var key = "citymustgrow.level." + level;
        return words.has(key) ? lower(words.word(key)) : "level " + level;
    }

    private static String lower(String name) {
        return name.isEmpty() ? name : name.substring(0, 1).toLowerCase(Locale.ROOT) + name.substring(1);
    }

    private static String pretty(String path) {
        var spaced = path.replace('_', ' ');
        return spaced.isEmpty() ? spaced : spaced.substring(0, 1).toUpperCase(Locale.ROOT) + spaced.substring(1);
    }

    /** {@code text} cut into lines no wider than {@code width}, at spaces (a word wider than a line stands alone). */
    public static List<String> wrap(String text, int width, ToIntFunction<String> measure) {
        var lines = new ArrayList<String>();
        var line = new StringBuilder();
        for (var word : text.split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            var longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && measure.applyAsInt(longer) > width) {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            } else {
                line.setLength(0);
                line.append(longer);
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }
}
