package com.devscafe.citymustgrow.common.map;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.app.GrowthProgram;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;

/**
 * The places of a village worth a mark of their own on the kingdom's map and the minimap (playtest
 * 2026-12-20: «more icons on the minimap for what matters in a village»): its center, where the bell
 * rings; its seat, if it stands apart from the center; its guard posts, church, tavern, market,
 * well, storehouse and forge. Sent as parties of kind {@code place/<what>} ({@link MapParties}), so
 * the map's wire is the same; the client draws each by its kind's look, on the map's places layer.
 *
 * <p>Which buildings are which place is one table ({@link #KINDS}): a building of a data pack's own
 * is a place once it has a row.
 */
public final class VillagePlaces {

    /** The prefix of the kind of every place. */
    public static final String PREFIX = "place/";
    public static final String CENTER = PREFIX + "center";
    public static final String SEAT = PREFIX + "seat";

    /** What place each building is, by its id. */
    static final Map<String, String> KINDS = Map.ofEntries(
            Map.entry("citymustgrow:town_hall", SEAT),
            Map.entry("citymustgrow:manor", SEAT),
            Map.entry("citymustgrow:castle", SEAT),
            Map.entry("citymustgrow:watchtower", PREFIX + "guard"),
            Map.entry("citymustgrow:archer_tower", PREFIX + "guard"),
            Map.entry("citymustgrow:garrison", PREFIX + "guard"),
            Map.entry("citymustgrow:chapel", PREFIX + "church"),
            Map.entry("citymustgrow:church", PREFIX + "church"),
            Map.entry("citymustgrow:cathedral", PREFIX + "church"),
            Map.entry("citymustgrow:tavern", PREFIX + "tavern"),
            Map.entry("citymustgrow:inn", PREFIX + "tavern"),
            Map.entry("citymustgrow:inn_2", PREFIX + "tavern"),
            Map.entry("citymustgrow:inn_3", PREFIX + "tavern"),
            Map.entry("citymustgrow:market", PREFIX + "market"),
            Map.entry("citymustgrow:well", PREFIX + "well"),
            Map.entry("citymustgrow:storehouse", PREFIX + "storehouse"),
            Map.entry("citymustgrow:forge", PREFIX + "forge"),
            Map.entry("citymustgrow:forge_2", PREFIX + "forge"),
            Map.entry("citymustgrow:forge_3", PREFIX + "forge"));

    private VillagePlaces() {
    }

    /** Every village's places in {@code level}: the map's source of them. */
    public static List<KingdomMap.Party> parties(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).all().stream()
                .sorted(Comparator.comparing(Village::id))
                .flatMap(village -> of(village).stream())
                .toList();
    }

    /**
     * The places of {@code village}: its center first, then each building of a place's kind that
     * stands (not one set aside or under way), at the middle of its lot; its name, and what building
     * it is, on each. The seat is a place of its own only where it does not hold the center.
     */
    public static List<KingdomMap.Party> of(Village village) {
        var places = new ArrayList<KingdomMap.Party>();
        var center = village.site().center();
        var seat = GrowthProgram.standing(village).filter(lot -> VillageLevel.isTownHall(lot.building())).findFirst();
        places.add(new KingdomMap.Party(CENTER, village.name(), center.x(), center.z(),
                seat.map(lot -> lot.building().path()).orElse("")));
        GrowthProgram.standing(village).forEach(lot -> kind(lot.building())
                .filter(kind -> !kind.equals(SEAT) || !holds(lot, center.x(), center.z()))
                .ifPresent(kind -> places.add(new KingdomMap.Party(kind, village.name(), lot.origin().x() + lot.width() / 2,
                        lot.origin().z() + lot.depth() / 2, lot.building().path()))));
        return places;
    }

    /** The place a building is, if it is one. */
    static Optional<String> kind(ResourceId building) {
        return Optional.ofNullable(KINDS.get(building.toString()));
    }

    private static boolean holds(Lot lot, int x, int z) {
        return x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ();
    }
}
