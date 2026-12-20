package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, when the player uses a village's lectern or asks with the book key
 * ({@link VillageSummaryRequest}): everything there is to know about the village, in one place. Ids,
 * not text: the client turns them into names in the player's language. Read-only.
 *
 * @param level      the village's level; {@code topLevel} the highest there is
 * @param prosperity 0 to 100
 * @param goals      what the next level asks, met or not, in the order written; empty at the top
 * @param pressures  the needs that press, the most pressing first
 * @param tree       every building the village may ever raise, lowest level first
 * @param jobs       workers per job id ({@code minecraft:farmer}, {@code citymustgrow:woodcutter})
 * @param stock      the largest stocks, by item id
 * @param needs      building ids the village would build next, in the order it would try them
 * @param wanted     materials its next building still lacks, by material ({@code #minecraft:logs} for a tag)
 * @param building   building id under construction, empty if none; {@code progress} percent of it
 * @param neighbours villages it trades with
 * @param chronicle  what happened to the village, latest first
 * @param kingdom    the kingdom the village is of, if its line has a capital
 * @param demolishing whether the work on {@code building} is taking it down
 * @param market     whether the market can be asked for from here ({@link BoardMarketRequest}): the book
 *                   was opened at the village's board and the village has no merchant of its own
 * @param fortune    how the village is faring, and the highest level it ever reached
 * @param days       the chronicle told in prose, a page a day (quiet days folded), oldest first
 */
public record VillageBook(String name, long day, int level, int topLevel, int prosperity, int population, int homes,
                          long treasury, List<Goal> goals, List<Pressure> pressures, List<Branch> tree, List<Count> jobs,
                          List<Count> stock, List<String> needs, List<Count> wanted, String building, int progress,
                          Defense defense, List<Neighbour> neighbours, int caravans, List<Event> chronicle,
                          Kingdom kingdom, boolean demolishing, boolean market, Fortune fortune,
                          List<ChroniclePage> days)
        implements CustomPacketPayload {

    /** No pages told in prose (the chronicle reads as its entries). */
    public VillageBook(String name, long day, int level, int topLevel, int prosperity, int population, int homes,
                       long treasury, List<Goal> goals, List<Pressure> pressures, List<Branch> tree, List<Count> jobs,
                       List<Count> stock, List<String> needs, List<Count> wanted, String building, int progress,
                       Defense defense, List<Neighbour> neighbours, int caravans, List<Event> chronicle,
                       Kingdom kingdom, boolean demolishing, boolean market, Fortune fortune) {
        this(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree, jobs, stock, needs,
                wanted, building, progress, defense, neighbours, caravans, chronicle, kingdom, demolishing, market, fortune,
                List.of());
    }

    /** Nothing said of how the village fares. */
    public VillageBook(String name, long day, int level, int topLevel, int prosperity, int population, int homes,
                       long treasury, List<Goal> goals, List<Pressure> pressures, List<Branch> tree, List<Count> jobs,
                       List<Count> stock, List<String> needs, List<Count> wanted, String building, int progress,
                       Defense defense, List<Neighbour> neighbours, int caravans, List<Event> chronicle,
                       Kingdom kingdom, boolean demolishing, boolean market) {
        this(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree, jobs, stock, needs,
                wanted, building, progress, defense, neighbours, caravans, chronicle, kingdom, demolishing, market, Fortune.NONE);
    }

    /** Opened anywhere but a board: no market from here. */
    public VillageBook(String name, long day, int level, int topLevel, int prosperity, int population, int homes,
                       long treasury, List<Goal> goals, List<Pressure> pressures, List<Branch> tree, List<Count> jobs,
                       List<Count> stock, List<String> needs, List<Count> wanted, String building, int progress,
                       Defense defense, List<Neighbour> neighbours, int caravans, List<Event> chronicle,
                       Kingdom kingdom, boolean demolishing) {
        this(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree, jobs, stock, needs,
                wanted, building, progress, defense, neighbours, caravans, chronicle, kingdom, demolishing, false);
    }

    /** A village of no kingdom, building or idle. */
    public VillageBook(String name, long day, int level, int topLevel, int prosperity, int population, int homes,
                       long treasury, List<Goal> goals, List<Pressure> pressures, List<Branch> tree, List<Count> jobs,
                       List<Count> stock, List<String> needs, List<Count> wanted, String building, int progress,
                       Defense defense, List<Neighbour> neighbours, int caravans, List<Event> chronicle) {
        this(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree, jobs, stock, needs,
                wanted, building, progress, defense, neighbours, caravans, chronicle, Kingdom.NONE, false);
    }

    /**
     * The kingdom a village is of: a capital and the villages of its line. {@code capital} is the
     * capital's name, empty for a village of no kingdom; {@code seat} whether this village is the
     * capital; {@code villages} how many the kingdom has, the capital counted.
     */
    public record Kingdom(String capital, boolean seat, int villages) {

        public static final Kingdom NONE = new Kingdom("", false, 0);

        static final StreamCodec<FriendlyByteBuf, Kingdom> CODEC = StreamCodec.of(
                (buffer, kingdom) -> {
                    buffer.writeUtf(kingdom.capital(), Wire.MAX_STRING);
                    buffer.writeBoolean(kingdom.seat());
                    buffer.writeVarInt(kingdom.villages());
                },
                buffer -> new Kingdom(Wire.readString(buffer), buffer.readBoolean(), buffer.readVarInt()));

        public boolean exists() {
            return !capital.isEmpty();
        }
    }

    /**
     * How the village is faring (decision historia-das-vilas §4): {@code condition} is a key the
     * client translates ({@code citymustgrow.condition.<key>}: in_crisis, declining, diminished,
     * flourishing, stable), empty when nothing is said; {@code peak} the highest level it reached.
     */
    public record Fortune(String condition, int peak) {

        public static final Fortune NONE = new Fortune("", 0);

        static final StreamCodec<FriendlyByteBuf, Fortune> CODEC = StreamCodec.of(
                (buffer, fortune) -> {
                    buffer.writeUtf(fortune.condition(), Wire.MAX_STRING);
                    buffer.writeVarInt(fortune.peak());
                },
                buffer -> new Fortune(Wire.readString(buffer), buffer.readVarInt()));

        public boolean known() {
            return !condition.isEmpty();
        }
    }

    /** An id and how many. */
    public record Count(String id, long amount) {

        static final StreamCodec<FriendlyByteBuf, Count> CODEC = StreamCodec.of(
                (buffer, count) -> {
                    buffer.writeUtf(count.id(), Wire.MAX_STRING);
                    buffer.writeVarLong(count.amount());
                },
                buffer -> new Count(Wire.readString(buffer), buffer.readVarLong()));
    }

    /**
     * One thing the next level asks. Counted ({@code metric} not empty): the village has
     * {@code have} of the {@code want} asked of that metric ({@code population},
     * {@code built.citymustgrow:farm}). Otherwise only {@code text}, the condition as the data pack
     * wrote it, says what is asked.
     */
    public record Goal(String text, String metric, long have, long want, boolean met) {

        static final StreamCodec<FriendlyByteBuf, Goal> CODEC = StreamCodec.of(
                (buffer, goal) -> {
                    buffer.writeUtf(goal.text(), Wire.MAX_STRING);
                    buffer.writeUtf(goal.metric(), Wire.MAX_STRING);
                    buffer.writeVarLong(goal.have());
                    buffer.writeVarLong(goal.want());
                    buffer.writeBoolean(goal.met());
                },
                buffer -> new Goal(Wire.readString(buffer), Wire.readString(buffer), buffer.readVarLong(),
                        buffer.readVarLong(), buffer.readBoolean()));

        public boolean counted() {
            return !metric.isEmpty();
        }
    }

    /**
     * A need that presses: its id ({@code citymustgrow:shelter}), how much (1 to 100), the building
     * the village answers it with (empty when its level opens none yet), whether the village is
     * saving for that answer, and the {@code works} that are no building it does for it meanwhile
     * ({@code citymustgrow:lamps}, {@code citymustgrow:wall}).
     */
    public record Pressure(String need, int pressure, String answer, boolean saving, List<String> works) {

        static final StreamCodec<FriendlyByteBuf, Pressure> CODEC = StreamCodec.of(
                (buffer, pressure) -> {
                    buffer.writeUtf(pressure.need(), Wire.MAX_STRING);
                    buffer.writeVarInt(pressure.pressure());
                    buffer.writeUtf(pressure.answer(), Wire.MAX_STRING);
                    buffer.writeBoolean(pressure.saving());
                    Wire.writeList(buffer, pressure.works(), ID);
                },
                buffer -> new Pressure(Wire.readString(buffer), buffer.readVarInt(), Wire.readString(buffer),
                        buffer.readBoolean(), Wire.readList(buffer, ID)));

        public Pressure {
            works = List.copyOf(works);
        }

        /** A need answered by a building, or by nothing yet. */
        public Pressure(String need, int pressure, String answer, boolean saving) {
            this(need, pressure, answer, saving, List.of());
        }

        /** Whether the village builds something for it. */
        public boolean answered() {
            return !answer.isEmpty();
        }
    }

    /**
     * A building of the tree: the level that opens it and how many the village has standing;
     * {@code from} is the building it is improved from where that one stands, empty for a building
     * raised on new land.
     */
    public record Branch(String building, int level, int standing, String from) {

        /** A building raised on new land. */
        public Branch(String building, int level, int standing) {
            this(building, level, standing, "");
        }

        static final StreamCodec<FriendlyByteBuf, Branch> CODEC = StreamCodec.of(
                (buffer, branch) -> {
                    buffer.writeUtf(branch.building(), Wire.MAX_STRING);
                    buffer.writeVarInt(branch.level());
                    buffer.writeVarInt(branch.standing());
                    buffer.writeUtf(branch.from(), Wire.MAX_STRING);
                },
                buffer -> new Branch(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(), Wire.readString(buffer)));
    }

    /** Something that happened to the village on {@code day}: {@code key} says what, {@code amount} how much. */
    public record Event(long day, String key, long amount) {

        static final StreamCodec<FriendlyByteBuf, Event> CODEC = StreamCodec.of(
                (buffer, event) -> {
                    buffer.writeVarLong(event.day());
                    buffer.writeUtf(event.key(), Wire.MAX_STRING);
                    buffer.writeVarLong(event.amount());
                },
                buffer -> new Event(buffer.readVarLong(), Wire.readString(buffer), buffer.readVarLong()));
    }

    /** What threatened the village these last few days: what its need for security weighs. */
    public record Lately(int hostilesSeen, int hostilesKilled, int villagersKilled, int buildingsDamaged) {

        public static final Lately QUIET = new Lately(0, 0, 0, 0);

        static final StreamCodec<FriendlyByteBuf, Lately> CODEC = StreamCodec.of(
                (buffer, lately) -> {
                    buffer.writeVarInt(lately.hostilesSeen());
                    buffer.writeVarInt(lately.hostilesKilled());
                    buffer.writeVarInt(lately.villagersKilled());
                    buffer.writeVarInt(lately.buildingsDamaged());
                },
                buffer -> new Lately(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));

        public boolean quiet() {
            return equals(QUIET);
        }
    }

    /** How the village defends itself right now, and what threatened it {@code lately}. */
    public record Defense(int guards, int borrowed, boolean alarm, int threats, int shelters, boolean townHall,
                          Lately lately) {

        static final StreamCodec<FriendlyByteBuf, Defense> CODEC = StreamCodec.of(
                (buffer, defense) -> {
                    buffer.writeVarInt(defense.guards());
                    buffer.writeVarInt(defense.borrowed());
                    buffer.writeBoolean(defense.alarm());
                    buffer.writeVarInt(defense.threats());
                    buffer.writeVarInt(defense.shelters());
                    buffer.writeBoolean(defense.townHall());
                    Lately.CODEC.encode(buffer, defense.lately());
                },
                buffer -> new Defense(buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readBoolean(), Lately.CODEC.decode(buffer)));

        /** Nothing seen lately. */
        public Defense(int guards, int borrowed, boolean alarm, int threats, int shelters, boolean townHall) {
            this(guards, borrowed, alarm, threats, shelters, townHall, Lately.QUIET);
        }
    }

    /** A neighbouring village: how far, how fond of each other, and whether a road joins them. */
    public record Neighbour(String name, int distance, int affinity, boolean road) {

        static final StreamCodec<FriendlyByteBuf, Neighbour> CODEC = StreamCodec.of(
                (buffer, neighbour) -> {
                    buffer.writeUtf(neighbour.name(), Wire.MAX_STRING);
                    buffer.writeVarInt(neighbour.distance());
                    buffer.writeVarInt(neighbour.affinity());
                    buffer.writeBoolean(neighbour.road());
                },
                buffer -> new Neighbour(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readBoolean()));
    }

    public static final Type<VillageBook> TYPE = new Type<>(ProtocolVersion.channel("village_book"));

    private static final StreamCodec<FriendlyByteBuf, String> ID = StreamCodec.of(
            (buffer, id) -> buffer.writeUtf(id, Wire.MAX_STRING), Wire::readString);

    public static final StreamCodec<FriendlyByteBuf, VillageBook> CODEC = StreamCodec.of(
            (buffer, book) -> {
                buffer.writeUtf(book.name(), Wire.MAX_STRING);
                buffer.writeVarLong(book.day());
                buffer.writeVarInt(book.level());
                buffer.writeVarInt(book.topLevel());
                buffer.writeVarInt(book.prosperity());
                buffer.writeVarInt(book.population());
                buffer.writeVarInt(book.homes());
                buffer.writeVarLong(book.treasury());
                Wire.writeList(buffer, book.goals(), Goal.CODEC);
                Wire.writeList(buffer, book.pressures(), Pressure.CODEC);
                Wire.writeList(buffer, book.tree(), Branch.CODEC);
                Wire.writeList(buffer, book.jobs(), Count.CODEC);
                Wire.writeList(buffer, book.stock(), Count.CODEC);
                Wire.writeList(buffer, book.needs(), ID);
                Wire.writeList(buffer, book.wanted(), Count.CODEC);
                buffer.writeUtf(book.building(), Wire.MAX_STRING);
                buffer.writeVarInt(book.progress());
                Defense.CODEC.encode(buffer, book.defense());
                Wire.writeList(buffer, book.neighbours(), Neighbour.CODEC);
                buffer.writeVarInt(book.caravans());
                Wire.writeList(buffer, book.chronicle(), Event.CODEC);
                Kingdom.CODEC.encode(buffer, book.kingdom());
                buffer.writeBoolean(book.demolishing());
                buffer.writeBoolean(book.market());
                Fortune.CODEC.encode(buffer, book.fortune());
                Wire.writeList(buffer, book.days(), ChroniclePage.CODEC);
            },
            buffer -> new VillageBook(Wire.readString(buffer), buffer.readVarLong(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarLong(), Wire.readList(buffer, Goal.CODEC), Wire.readList(buffer, Pressure.CODEC),
                    Wire.readList(buffer, Branch.CODEC), Wire.readList(buffer, Count.CODEC),
                    Wire.readList(buffer, Count.CODEC), Wire.readList(buffer, ID), Wire.readList(buffer, Count.CODEC),
                    Wire.readString(buffer), buffer.readVarInt(), Defense.CODEC.decode(buffer),
                    Wire.readList(buffer, Neighbour.CODEC), buffer.readVarInt(), Wire.readList(buffer, Event.CODEC),
                    Kingdom.CODEC.decode(buffer), buffer.readBoolean(), buffer.readBoolean(), Fortune.CODEC.decode(buffer),
                    Wire.readList(buffer, ChroniclePage.CODEC)));

    public VillageBook {
        goals = List.copyOf(goals);
        pressures = List.copyOf(pressures);
        tree = List.copyOf(tree);
        jobs = List.copyOf(jobs);
        stock = List.copyOf(stock);
        needs = List.copyOf(needs);
        wanted = List.copyOf(wanted);
        neighbours = List.copyOf(neighbours);
        chronicle = List.copyOf(chronicle);
        days = List.copyOf(days);
    }

    /** The same book, with the market to be had from where it was opened, or not. */
    public VillageBook withMarket(boolean here) {
        return new VillageBook(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree,
                jobs, stock, needs, wanted, building, progress, defense, neighbours, caravans, chronicle, kingdom, demolishing, here,
                fortune, days);
    }

    /** The same book, saying how the village fares. */
    public VillageBook withFortune(Fortune faring) {
        return new VillageBook(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree,
                jobs, stock, needs, wanted, building, progress, defense, neighbours, caravans, chronicle, kingdom, demolishing,
                market, faring, days);
    }

    /** The same book, with its chronicle told in prose. */
    public VillageBook withDays(List<ChroniclePage> told) {
        return new VillageBook(name, day, level, topLevel, prosperity, population, homes, treasury, goals, pressures, tree,
                jobs, stock, needs, wanted, building, progress, defense, neighbours, caravans, chronicle, kingdom, demolishing,
                market, fortune, told);
    }

    /** Whether the village once stood higher than it does now. */
    public boolean fallen() {
        return fortune.peak() > level;
    }

    /** Whether there is a level above the village's. */
    public boolean canRise() {
        return level < topLevel;
    }

    @Override
    public Type<VillageBook> type() {
        return TYPE;
    }
}
