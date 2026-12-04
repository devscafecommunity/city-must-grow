package com.devscafe.citymustgrow.common.server;

import com.devscafe.citymustgrow.common.content.ContentHolder;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.storehouse.LevelStorehouse;
import com.devscafe.citymustgrow.common.work.PhysicalWork;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.SettlementDetector;
import com.devscafe.citymustgrow.core.app.SimulationService;
import com.devscafe.citymustgrow.core.app.StorehouseKeeper;
import com.devscafe.citymustgrow.core.app.VillageFounder;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The villages of one dimension and the use cases that act on them. */
public final class DimensionRuntime {

    private final ServerLevel level;
    private final VillagesSavedData villages;
    private final VillageFounder founder;
    private final SimulationService simulation;
    private final SettlementDetector detector;
    private final PhysicalWork physicalWork;
    private final StorehouseKeeper storehouses;

    private DimensionRuntime(ServerLevel level, VillagesSavedData villages, VillageFounder founder,
                             SimulationService simulation, SettlementDetector detector, PhysicalWork physicalWork,
                             StorehouseKeeper storehouses) {
        this.level = level;
        this.villages = villages;
        this.founder = founder;
        this.simulation = simulation;
        this.detector = detector;
        this.physicalWork = physicalWork;
        this.storehouses = storehouses;
    }

    static DimensionRuntime create(ServerLevel level, ContentHolder content, VillageNamer namer) {
        VillagesSavedData villages = level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE);
        GameClock clock = level::getGameTime;
        long seed = level.getSeed();
        long dimensionSalt = level.dimension().identifier().toString().hashCode();
        var storehouses = new StorehouseKeeper(villages, new LevelStorehouse(level));
        return new DimensionRuntime(level, villages,
                new VillageFounder(villages, clock, seed),
                new SimulationService(villages, clock, content::simulator, storehouses::keep),
                new SettlementDetector(villages, clock, namer, seed, dimensionSalt),
                new PhysicalWork(level, villages),
                storehouses);
    }

    public ServerLevel level() {
        return level;
    }

    public VillagesSavedData villages() {
        return villages;
    }

    public VillageFounder founder() {
        return founder;
    }

    public PhysicalWork physicalWork() {
        return physicalWork;
    }

    /** Scheduler job: keep every village's warehouse chest in sync with its stock. */
    void keepStorehouses() {
        storehouses.keepAll();
    }

    void advanceNextVillage() {
        simulation.advanceNext();
    }

    /** Scheduler job: look for new villages around the players of this dimension. */
    void detectAroundPlayers() {
        detectAround(level.players().stream().map(ServerPlayer::blockPosition).toList());
    }

    public List<Village> detectAround(Collection<BlockPos> origins) {
        return origins.isEmpty() ? List.of() : detector.detect(SettlementScanner.scan(level, origins));
    }
}
