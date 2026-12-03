package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** Villages are written to disk by vanilla and read back identically, data fixers included. */
final class PersistenceGameTests {

    private PersistenceGameTests() {
    }

    static void villagesSurviveDiskRoundTrip(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var storage = server.overworld().getDataStorage();
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Round Trip", 99L, 0L);
        village.growPopulation(5);
        village.stockpile().deposit(ResourceId.parse("bread"), 42);
        villages(helper).save(village);

        storage.saveAndJoin();
        var ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var fromDisk = VillagesSavedData.CODEC.parse(ops, readFromDisk(storage).get("data")).getOrThrow();

        helper.assertValueEqual(village.snapshot(),
                fromDisk.find(village.id()).map(Village::snapshot).orElse(null), "village read back from disk");
        helper.succeed();
    }

    /** Same path vanilla uses on load: read the file and run it through the data fixers. */
    private static CompoundTag readFromDisk(DimensionDataStorage storage) {
        var type = VillagesSavedData.TYPE;
        try {
            return storage.readTagFromDisk(type.id(), type.dataFixType(),
                    SharedConstants.getCurrentVersion().dataVersion().version());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
