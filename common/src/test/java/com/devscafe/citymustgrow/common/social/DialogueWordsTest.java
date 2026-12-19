package com.devscafe.citymustgrow.common.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.social.Ambient;
import com.devscafe.citymustgrow.core.social.Bond;
import com.devscafe.citymustgrow.core.social.Conduct;
import com.devscafe.citymustgrow.core.social.Courtship;
import com.devscafe.citymustgrow.core.social.Speech;
import com.devscafe.citymustgrow.core.social.Gesture;
import com.devscafe.citymustgrow.core.social.Memory;
import com.devscafe.citymustgrow.core.social.Ties;
import com.devscafe.citymustgrow.core.social.Band;
import com.devscafe.citymustgrow.core.social.Conversation;
import com.devscafe.citymustgrow.core.social.Conversation.Facts;
import com.devscafe.citymustgrow.core.social.Conversation.Need;
import com.devscafe.citymustgrow.core.social.Conversation.Rumour;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.social.Favour;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.social.Mood;
import com.devscafe.citymustgrow.core.social.Relation;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Every line the village's people can say has words in both languages the mod ships (pt_pt and
 * en_us), and every line the languages word is said by someone: the conversation, the gifts, the
 * greetings and the talk overheard are swept over many people, days, relations, families and
 * moods. The greetings and the talk overheard are worded on the server, where a missing key would
 * show as the key itself.
 */
class DialogueWordsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Pattern KEY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:", Pattern.MULTILINE);
    private static final List<ResourceId> TRADES = List.of("farmer", "fisherman", "shepherd", "fletcher", "librarian",
            "cartographer", "cleric", "armorer", "weaponsmith", "toolsmith", "butcher", "leatherworker", "mason").stream()
            .map(path -> ResourceId.of("minecraft", path)).collect(java.util.stream.Collectors.collectingAndThen(
                    java.util.stream.Collectors.toCollection(ArrayList::new), trades -> {
                        // The mod's own trades speak of their work too.
                        java.util.Arrays.stream(com.devscafe.citymustgrow.common.profession.OwnProfession.values())
                                .map(com.devscafe.citymustgrow.common.profession.OwnProfession::id).forEach(trades::add);
                        return List.copyOf(trades);
                    }));
    private static final List<ResourceId> OFFICES = List.of("guard", "archer", "heavy_guard", "spotter", "cleric", "builder",
            "woodcutter", "farmer", "miner", "caravaneer", "settler").stream().map(path -> ResourceId.of("citymustgrow", path)).toList();
    private static final ResourceId PLANKS = ResourceId.parse("minecraft:oak_planks");

    private static Set<String> keys(String language) throws IOException {
        var keys = new TreeSet<String>();
        var matcher = KEY.matcher(Files.readString(LANG.resolve(language + ".json")));
        while (matcher.find()) {
            keys.add(matcher.group(1));
        }
        return keys;
    }

    private static Optional<ResourceId> job(int person) {
        return switch (person % 3) {
            case 0 -> Optional.empty();
            case 1 -> Optional.of(TRADES.get(person % TRADES.size()));
            default -> Optional.of(OFFICES.get(person % OFFICES.size()));
        };
    }

    private static Facts facts(int person, long day, int shape) {
        var news = shape == 0 ? List.of(new Chronicle.Entry(day, "born", 2)) : List.<Chronicle.Entry>of();
        var rumours = shape == 2 ? List.of(new Rumour("Vila Nova", 3, false), new Rumour("Sé", 6, true)) : List.<Rumour>of();
        var others = switch (shape) {
            case 0 -> List.<Conversation.Other>of();
            case 1 -> List.of(new Conversation.Other(new InhabitantId(new UUID(day, 1)), "Rita", Ambient.Kin.values()[(int) (day % 5)]));
            default -> java.util.stream.IntStream.range(0, 12)
                    .mapToObj(other -> new Conversation.Other(new InhabitantId(new UUID(other * 31L + day, person)), "Rui", Ambient.Kin.NONE))
                    .toList();
        };
        var routine = Conversation.Routine.values()[(int) ((person + day + shape) % 3)];
        return new Facts("Ribeira", job(person), person % 3 == 2, 1 + (int) ((person + day) % 5), shape == 3 && person % 2 == 0,
                shape % 2 == 0 && person % 2 == 0 ? Optional.of("Ana") : Optional.empty(), shape == 2 ? 2 : 0,
                shape == 1 ? List.of("Rui & Eva") : List.of(), news, rumours, shape, shape == 1 ? 1 : 0, (shape * 30 + person * 7) % 100,
                shape == 2 && person % 4 == 0,
                shape == 3 ? Optional.of(ResourceId.parse("citymustgrow:well")) : Optional.empty(),
                shape == 0 ? Optional.of(new Need(PLANKS, 9)) : Optional.empty(), others, routine);
    }

    /** What someone may keep of the player, by {@code which}: nothing, each memory, a keepsake long ago. */
    private static Ties ties(int which, long day) {
        var kinds = Memory.Kind.values();
        if (which < kinds.length) {
            var kind = kinds[which];
            boolean gift = kind == Memory.Kind.LOVED_GIFT || kind == Memory.Kind.DISLIKED_GIFT;
            return Ties.NONE.remembering(new Memory(kind, day - 1, gift ? Optional.of(PLANKS) : Optional.empty(), false));
        }
        return which == kinds.length ? Ties.NONE.gave(day - 30) : Ties.NONE;
    }

    /**
     * Every way a marriage can be told: each kind as news (and with a player, with someone of another
     * village, run off and still away), each tale of an older one.
     */
    private static List<Wedding.Told> told() {
        var told = new ArrayList<Wedding.Told>();
        for (var kind : Wedding.Kind.values()) {
            told.add(new Wedding.Told("Ana", "Rui", kind, Optional.empty(), true, false));
            told.add(new Wedding.Told("Ana", "Steve", kind, Optional.empty(), true, true));
            told.add(new Wedding.Told("Ana", "Rui", kind, Optional.empty(), true, false, false, "Sé"));
            told.add(new Wedding.Told("Ana", "Rui", kind, Optional.of(Wedding.Tale.ESTRANGED), false, false, true, ""));
            for (var tale : Wedding.Tale.values()) {
                told.add(new Wedding.Told("Ana", "Rui", kind, Optional.of(tale), false, false));
            }
        }
        return told;
    }

    /** What is said of the village's marriages: as news, of others, of their own, and overheard. */
    private static void weddings(List<Line> said, InhabitantId id, int person, long day) {
        var friend = new Relation(50, -1, -1, 0);
        for (var told : told()) {
            var base = facts(person, day, 1);
            var facts = new Facts(base.village(), base.job(), base.serving(), base.level(), false, Optional.of("Rui"), 0, List.of(),
                    List.of(), List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty(), base.others(), Conversation.Routine.FREE,
                    List.of(told), Optional.of(told));
            for (var topic : new Topic[] {Topic.NEWS, Topic.PEOPLE, Topic.FAMILY}) {
                said.add(Conversation.answer(id, friend, topic, facts, Optional.empty(), day).line());
            }
            for (long moment = 0; moment < 4; moment++) {
                var scene = new Ambient.Scene(new Ambient.Voice(id, "Eva", Optional.empty()),
                        new Ambient.Voice(new InhabitantId(new UUID(day, person + 1)), "Rita", Optional.empty()), Ambient.Kin.NONE, Band.NEUTRAL,
                        "Steve", List.of(), Mood.CALM, Optional.empty(), Ambient.Time.DAY, day, moment + 4 * day, Optional.empty(),
                        Optional.of(told));
                said.addAll(Ambient.exchange(scene).lines());
            }
        }
    }

    private static Relation relation(long day) {
        return new Relation(90, -1, -1, 0);
    }

    /**
     * What the player's spouse says of the marriage (§8.8): every kind, every fate, run off and
     * estranged or forgiven, remarried with and without the one lost; and how an unhappy one greets.
     */
    private static void spouses(List<Line> said, InhabitantId id, Relation relation, long day) {
        for (var kind : Wedding.Kind.values()) {
            for (var fate : Wedding.Fate.values()) {
                for (var tale : new Wedding.Tale[] {Wedding.Tale.ESTRANGED, Wedding.Tale.FORGIVEN}) {
                    for (var former : List.of(Optional.<String>empty(), Optional.of("Inês"))) {
                        var wedded = new Conversation.Wedded(kind, fate, Optional.of(tale), former);
                        said.add(Conversation.spouse(id, wedded, day));
                        said.add(Conversation.encounter(id, relation, Ties.NONE, Topic.FAMILY, facts(0, day, 3), Optional.empty(), day, true,
                                Optional.of(wedded)).line());
                    }
                }
            }
        }
        for (var fate : Wedding.Fate.values()) {
            for (var time : Ambient.Time.values()) {
                said.add(Ambient.spouseGreeting(id, time, "Steve", day, fate));
            }
        }
    }

    /** Everything said over the sweep. */
    private static Set<Line> said() {
        var said = new ArrayList<Line>();
        for (int person = 0; person < 60; person++) {
            var id = new InhabitantId(new UUID(person * 1_000_003L, person * 7_919L));
            for (long day = 0; day < 12; day++) {
                for (int value : new int[] {-80, -20, 0, 20, 50, 90}) {
                    var relation = new Relation(value, -1, -1, 0);
                    for (int shape = 0; shape < 4; shape++) {
                        var open = shape == 1 ? Optional.of(new Favour(PLANKS, 9, 2, day)) : Optional.<Favour>empty();
                        for (var topic : Topic.values()) {
                            said.add(Conversation.answer(id, relation, topic, facts(person, day, shape), open, day).line());
                            said.add(Conversation.encounter(id, relation, ties((person + shape + topic.ordinal()) % 9, day), topic,
                                    facts(person, day, shape), open, day).line());
                        }
                        said.add(Conversation.encounter(id, relation, Ties.NONE, Topic.FAMILY, facts(person, day, shape), open, day,
                                true).line());
                        for (var approach : Speech.Approach.values()) {
                            var refusing = Ties.NONE.refusing(Topic.RUMOURS, day);
                            var conduct = new Conduct(0, shape * 30 - 40, 0, shape * 30 - 40);
                            said.add(Speech.press(approach, id, relation, refusing, conduct, new Speech.Appearance(shape * 6, shape == 3), day).line());
                            said.add(Speech.press(approach, id, relation, shape == 0 ? Ties.NONE : refusing.pressed(day), conduct,
                                    Speech.Appearance.PLAIN, day).line());
                        }
                        courting(said, id, relation, person, day, shape);
                        for (var gesture : Gesture.values()) {
                            for (var mood : Mood.values()) {
                                said.add(gesture.taken(id, relation, shape == 3 ? Ties.NONE.gestured(day) : Ties.NONE, mood, day).line());
                            }
                        }
                    }
                }
                for (var how : Conversation.Gift.values()) {
                    said.add(Conversation.gift(id, how, how == Conversation.Gift.NOTHING ? Optional.empty() : Optional.of(PLANKS), day));
                }
                weddings(said, id, person, day);
                spouses(said, id, relation(day), day);
                said.add(Conversation.favourThanks(id, 3, PLANKS, day));
                said.add(Conversation.favourDone(id, day));
                for (var time : Ambient.Time.values()) {
                    said.add(Ambient.spouseGreeting(id, time, "Steve", day));
                }
                for (var band : Band.values()) {
                    for (var time : Ambient.Time.values()) {
                        for (var mood : Mood.values()) {
                            said.add(Ambient.greeting(id, band, time, mood, "Steve", day));
                        }
                    }
                }
                for (var kin : Ambient.Kin.values()) {
                    for (var mood : Mood.values()) {
                        for (var band : new Band[] {Band.HOSTILE, Band.NEUTRAL, Band.FRIEND}) {
                            for (long moment = 0; moment < 3; moment++) {
                                var scene = new Ambient.Scene(new Ambient.Voice(id, "Ana", job(person)),
                                        new Ambient.Voice(new InhabitantId(new UUID(day, person)), "Rui", Optional.empty()), kin, band,
                                        "Steve", List.of(new Chronicle.Entry(4, "born", 1)), mood,
                                        day % 2 == 0 ? Optional.of(ResourceId.parse("citymustgrow:market")) : Optional.empty(),
                                        Ambient.Time.values()[(int) ((day + moment) % 4)], 5, moment + 3 * day,
                                        moment == 0 ? Optional.empty()
                                                : Optional.of(new Ambient.Third("Eva", moment == 1 ? Bond.FRIENDS : Bond.RIVALS)));
                                said.addAll(Ambient.exchange(scene).lines());
                            }
                        }
                    }
                }
            }
        }
        // Every trade speaks of its work, over enough days to say it every way it has.
        var friend = new Relation(50, -1, -1, 0);
        for (var trade : TRADES) {
            for (long day = 0; day < 40; day++) {
                var id = new InhabitantId(new UUID(trade.hashCode(), day));
                var facts = new Facts("Ribeira", Optional.of(trade), false, 3, false, Optional.empty(), 0, List.of(), List.of(),
                        List.of(), 0, 0, 50, false, Optional.empty(), Optional.empty());
                said.add(Conversation.answer(id, friend, Topic.WORK, facts, Optional.empty(), day).line());
            }
        }
        return new LinkedHashSet<>(said);
    }

    private static final com.devscafe.citymustgrow.core.village.VillageId VILLAGE = new com.devscafe.citymustgrow.core.village.VillageId(
            new UUID(3, 3));

    /** Courting {@code id}, every way it can go. */
    private static void courting(List<Line> said, InhabitantId id, Relation relation, int person, long day, int shape) {
        var conducts = List.of(Conduct.UNKNOWN, new Conduct(-90, -90, -90, -90), new Conduct(90, 90, 90, 90));
        var conduct = conducts.get((person + shape) % 3);
        var suitors = List.of(new Courtship.Suitor(true, false, false), new Courtship.Suitor(false, false, false),
                new Courtship.Suitor(true, true, false), new Courtship.Suitor(true, false, true));
        var other = new InhabitantId(new UUID(77, 77));
        var hearts = List.of(Courtship.Heart.FREE,
                new Courtship.Heart(Optional.of(new Courtship(VILLAGE, id, 10, -1, 0)), Optional.empty()),
                new Courtship.Heart(Optional.of(new Courtship(VILLAGE, other, 10, -1, 0)), Optional.empty()),
                new Courtship.Heart(Optional.empty(), Optional.of(new Courtship.Marriage(VILLAGE, other, 0, false))),
                new Courtship.Heart(Optional.empty(), Optional.of(new Courtship.Marriage(VILLAGE, id, 0, false))));
        for (var suitor : suitors) {
            for (var heart : hearts) {
                said.add(Courtship.begin(VILLAGE, id, suitor, relation, shape == 1 ? Ties.NONE.closedUntil(day + 5) : Ties.NONE, conduct,
                        heart, day).line());
            }
        }
        var court = new Courtship(VILLAGE, id, shape * 34, shape == 2 ? day : -1, 0);
        for (var mood : Mood.values()) {
            said.add(court.scene(relation, conduct, mood, day).line());
        }
        said.add(court.propose(relation, shape == 1 ? List.of("Rui") : List.of(), shape != 0, day).line());
        said.add(new Courtship(VILLAGE, id, Courtship.RIPE, -1, 0).propose(relation, shape == 1 ? List.of("Rui") : List.of(),
                shape % 2 == 0, day).line());
        said.add(Courtship.notCourted(id, day));
        // The other kinds of marriage: a humble family, a widowed player, run off, offered a hand or protection.
        var ripe = new Courtship(VILLAGE, id, Courtship.VILLAGE_RIPE + shape * 15, -1, 0);
        var brave = new Conduct(40, 40, 40, 40);
        for (boolean humble : new boolean[] {true, false}) {
            for (boolean widowedPlayer : new boolean[] {true, false}) {
                for (int bread : new int[] {0, Courtship.FEAST}) {
                    var proposal = new Courtship.Proposal(relation, shape == 1 ? List.of("Rui") : List.of(), humble, false, widowedPlayer,
                            false, shape == 2 ? Courtship.DOWRY : 0, bread, conduct, false);
                    said.add(ripe.propose(proposal, day).line());
                    said.add(ripe.elope(proposal, day).line());
                }
            }
        }
        var free = new Courtship.Suitor(true, false, false);
        for (boolean widowed : new boolean[] {true, false}) {
            for (int bread : new int[] {0, Courtship.FEAST}) {
                var proposal = new Courtship.Proposal(relation, List.of(), false, widowed, false, !widowed, 0, bread,
                        shape % 2 == 0 ? brave : conduct, shape != 3);
                said.add(Courtship.offer(id, free, Courtship.Heart.FREE, proposal, day).line());
            }
        }
    }

    @Test
    void every_line_said_has_words_in_portuguese_and_english() throws IOException {
        var portuguese = keys("pt_pt");
        var english = keys("en_us");
        var missing = new TreeSet<String>();
        for (var line : said()) {
            for (var words : List.of(portuguese, english)) {
                if (!words.contains(line.key())) {
                    missing.add(line.key());
                }
                if (!line.fallback().isEmpty() && !words.contains(line.fallback())) {
                    missing.add(line.fallback());
                }
            }
        }
        assertThat(missing).as("lines with no words").isEmpty();
    }

    @Test
    void every_dialogue_line_the_languages_word_is_said_by_someone() throws IOException {
        var spoken = new TreeSet<String>();
        for (var line : said()) {
            spoken.add(line.key());
            if (!line.fallback().isEmpty()) {
                spoken.add(line.fallback());
            }
        }
        var unsaid = keys("pt_pt").stream()
                .filter(key -> key.startsWith("citymustgrow.talk.") || key.startsWith("citymustgrow.gossip.")
                        || key.startsWith("citymustgrow.act.") || key.startsWith("citymustgrow.speech.")
                        || key.startsWith("citymustgrow.court.")
                        || key.startsWith("citymustgrow.greet.") && !key.equals("citymustgrow.greet.said"))
                .filter(key -> !spoken.contains(key)).toList();
        assertThat(unsaid).as("words nobody says").isEmpty();
    }

    @Test
    void the_same_line_is_worded_with_as_many_arguments_in_both_languages() throws IOException {
        var portuguese = Files.readString(LANG.resolve("pt_pt.json"));
        var english = Files.readString(LANG.resolve("en_us.json"));
        for (var key : keys("pt_pt")) {
            if (key.startsWith("citymustgrow.talk.") || key.startsWith("citymustgrow.gossip.") || key.startsWith("citymustgrow.greet.")
                    || key.startsWith("citymustgrow.act.") || key.startsWith("citymustgrow.speech.")
                    || key.startsWith("citymustgrow.court.")) {
                assertThat(arguments(english, key)).as(key).isEqualTo(arguments(portuguese, key));
            }
        }
    }

    /** The highest argument a line's words take ({@code %s} counted in order, {@code %n$s} by number). */
    private static int arguments(String file, String key) {
        var matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(file);
        assertThat(matcher.find()).as(key).isTrue();
        var words = matcher.group(1);
        int sequential = 0;
        int highest = 0;
        var argument = Pattern.compile("%(?:(\\d+)\\$)?s").matcher(words);
        while (argument.find()) {
            highest = Math.max(highest, argument.group(1) == null ? ++sequential : Integer.parseInt(argument.group(1)));
        }
        return highest;
    }
}
