package com.devscafe.citymustgrow.common.info;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.defense.LevelDefense;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.app.Kingdoms;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.network.Neighbourhood;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.village.Incidents;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.protocol.VillageStatus;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * What players may know about a village, read from the running simulation: the HUD line
 * ({@link VillageStatus}) and the village book ({@link VillageBook}). Read-only: nothing here
 * changes the village, the player is no mayor.
 */
public final class VillageInfo {

    /** A player this close to a village's center is in it. */
    public static final int RADIUS = 48;
    /** The book lists this many of the largest stocks. */
    static final int STOCK_LINES = 36;

    private VillageInfo() {
    }

    public static VillageStatus status(DimensionRuntime dimension, Village village) {
        var report = dimension.defense().report(village.id());
        return new VillageStatus(true, village.name(), village.level(),
                report.map(LevelDefense.Report::alarm).orElse(false),
                report.map(found -> found.pressing().size()).orElse(0));
    }

    /** The kingdom the village is of: its capital's name, whether it is the capital, and how many villages it has. */
    private static VillageBook.Kingdom kingdom(DimensionRuntime dimension, Village village) {
        var book = dimension.network().network().colonies();
        return book.capitalOf(village.id())
                .flatMap(capital -> dimension.villages().find(capital))
                .map(capital -> new VillageBook.Kingdom(clip(capital.name()), capital.id().equals(village.id()),
                        Kingdoms.size(village, dimension.villages(), book)))
                .orElse(VillageBook.Kingdom.NONE);
    }

    /**
     * A village in a few words, for the summary key: its name and level, its people and beds, its
     * prosperity and treasury, what it builds, and that its book is read at its board.
     */
    public static net.minecraft.network.chat.Component summary(VillageBook book) {
        var line = net.minecraft.network.chat.Component.translatable("citymustgrow.summary", book.name(),
                net.minecraft.network.chat.Component.translatableWithFallback("citymustgrow.level." + book.level(), "level " + book.level()),
                book.population(), book.homes(), book.prosperity(), book.treasury());
        if (!book.building().isEmpty()) {
            var path = book.building().substring(book.building().indexOf(':') + 1);
            line.append(net.minecraft.network.chat.Component.translatable("citymustgrow.summary.building",
                    net.minecraft.network.chat.Component.translatableWithFallback("citymustgrow.building." + path, path), book.progress()));
        }
        return line.append(net.minecraft.network.chat.Component.translatable("citymustgrow.summary.board"));
    }

    public static VillageBook book(DimensionRuntime dimension, Village village, long gameTime) {
        var status = status(dimension, village);
        var report = dimension.defense().report(village.id());
        var growth = dimension.growth();
        int guards = report.map(found -> found.guards().size()).orElse(dimension.defense().hiredGuards(village.id()).size());
        var building = village.construction().map(construction -> construction.lot().building().toString()).orElse("");
        var goals = growth.goals(village).stream()
                .map(goal -> new VillageBook.Goal(clip(goal.requirement().text()), goal.metric(), (long) Math.floor(goal.have()),
                        (long) Math.ceil(goal.want()), goal.met()))
                .toList();
        var pressures = growth.ranking(village).stream()
                .filter(ranked -> ranked.pressure() > 0)
                .map(ranked -> new VillageBook.Pressure(ranked.need().id().toString(),
                        (int) Math.max(1, Math.round(ranked.pressure())),
                        ranked.answers().stream().findFirst().map(type -> type.id().toString()).orElse(""),
                        ranked.committed(), ranked.works().stream().map(work -> work.id().toString()).toList()))
                .toList();
        var tree = growth.tree().stream()
                .map(type -> new VillageBook.Branch(type.id().toString(), type.level(), village.standing(type.id()),
                        growth.improvedFrom(type.id()).stream().findFirst().map(Object::toString).orElse("")))
                .toList();
        var chronicle = village.life().chronicle().entries().reversed().stream()
                .map(entry -> new VillageBook.Event(entry.day() + 1, entry.key(), entry.amount()))
                .toList();
        var jobs = village.workforce().assignments().entrySet().stream()
                .map(job -> new VillageBook.Count(job.getKey().toString(), job.getValue()))
                .toList();
        var stock = village.stockpile().snapshot().entrySet().stream()
                .filter(entry -> entry.getValue() > 0 && !entry.getKey().equals(Market.CURRENCY))
                .sorted(Comparator.comparing(Map.Entry<ResourceId, Long>::getValue)
                        .reversed().thenComparing(Map.Entry::getKey))
                .limit(STOCK_LINES)
                .map(entry -> new VillageBook.Count(entry.getKey().toString(), entry.getValue()))
                .toList();
        var needs = dimension.growth().needs(village).stream().map(BuildingType::id).map(Object::toString).toList();
        var wanted = dimension.growth().materialsWanted(village.id()).entrySet().stream()
                .map(want -> new VillageBook.Count(want.getKey().toString(), want.getValue()))
                .sorted(Comparator.comparing(VillageBook.Count::id))
                .toList();
        var defense = new VillageBook.Defense(guards, report.map(found -> found.borrowed().size()).orElse(0),
                status.alarm(), status.threats(), report.map(found -> found.shelters()).orElse(0),
                TownHall.built(village).isPresent(), new VillageBook.Lately(
                        (int) village.lately(Incidents.Kind.HOSTILES_SEEN), (int) village.lately(Incidents.Kind.HOSTILES_KILLED),
                        (int) village.lately(Incidents.Kind.VILLAGERS_KILLED),
                        (int) village.lately(Incidents.Kind.BUILDINGS_DAMAGED)));
        var network = dimension.network();
        List<VillageBook.Neighbour> neighbours = Neighbourhood.of(dimension.villages().all(),
                        network.settings().neighbourRadius()).lanes().stream()
                .filter(lane -> lane.link().involves(village.id()))
                .map(lane -> new VillageBook.Neighbour(
                        dimension.villages().find(lane.link().other(village.id())).map(Village::name).orElse("?"),
                        lane.distance(), network.network().affinity(lane.link()),
                        network.network().road(lane.link()).isPresent()))
                .sorted(Comparator.comparingInt(VillageBook.Neighbour::distance))
                .toList();
        // A merchant's caravan on its way with the village's order is a caravan too (village-progression §15).
        int caravans = (int) network.network().caravans().stream().filter(caravan -> caravan.involves(village.id())).count()
                + dimension.orders().open(village.id()).size();
        return new VillageBook(village.name(), GameTime.day(gameTime) + 1, village.level(), growth.topLevel(),
                growth.prosperity(village), village.population(), village.homes(),
                village.stockpile().amount(Market.CURRENCY), goals, pressures, tree, jobs, stock, needs, wanted, building,
                dimension.constructionProgress(village).orElse(0), defense, neighbours, caravans, chronicle,
                kingdom(dimension, village), village.construction().filter(Construction::demolition).isPresent())
                .withFortune(new VillageBook.Fortune(growth.condition(village).key(), village.peakLevel()))
                .withDays(com.devscafe.citymustgrow.common.chronicle.ChronicleBook.pages(dimension.level(), village,
                        growth.condition(village).key()));
    }

    /** A condition as its data pack wrote it, short enough for the wire. */
    private static String clip(String text) {
        return text.length() <= MOST_TEXT ? text : text.substring(0, MOST_TEXT - 1) + "…";
    }

    /** The longest condition text sent whole. */
    static final int MOST_TEXT = 120;
}
