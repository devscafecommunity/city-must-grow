package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Personas;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/**
 * Market posts (Phase 4): a village that built its market ({@code citymustgrow:market}) has a
 * dedicated merchant there, an actor of the {@code citymustgrow:merchant} persona that keeps to its
 * stall; using it opens the village's market ({@link Markets#onEntityUse}). Checked now and then
 * (scheduler job): a merchant that is gone is replaced, only where a player is near.
 */
public final class LevelMerchants {

    public static final ResourceId MARKET = ResourceId.parse("citymustgrow:market");
    public static final ResourceId MERCHANT = ResourceId.parse("citymustgrow:merchant");
    /** The merchant strolls this far from its stall at most. */
    static final int STALL_RADIUS = 6;
    /** A merchant of the village this close to the stall counts as present. */
    private static final int LOOK_AROUND = 24;

    private final ServerLevel level;
    private final VillageRepository villages;
    private final Personas personas;

    public LevelMerchants(ServerLevel level, VillageRepository villages, Personas personas) {
        this.level = level;
        this.villages = villages;
        this.personas = personas;
    }

    /** Scheduler job. */
    public void keep() {
        villages.all().forEach(village -> stall(village).ifPresent(stall -> staff(village, stall)));
    }

    /** Where the village's merchant stands: the middle of its built market lot. */
    public static Optional<BlockPos> stall(Village village) {
        var underway = village.construction().map(construction -> construction.lot());
        return village.plan().lots().stream()
                .filter(lot -> lot.building().equals(MARKET))
                .filter(lot -> underway.map(building -> !building.equals(lot)).orElse(true))
                .findFirst()
                .map(LevelMerchants::middle);
    }

    /** The village's merchant near its stall, if one is there. */
    public Optional<Actor> merchant(Village village, BlockPos stall) {
        return level.getEntitiesOfClass(Actor.class, new AABB(stall).inflate(LOOK_AROUND),
                        actor -> actor.isAlive() && actor.village().filter(village.id()::equals).isPresent()
                                && actor.persona().filter(MERCHANT::equals).isPresent())
                .stream().findFirst();
    }

    private void staff(Village village, BlockPos stall) {
        if (!level.isPositionEntityTicking(stall)) {
            return;
        }
        var present = merchant(village, stall);
        if (present.isPresent()) {
            if (!present.get().hasHome()) {
                present.get().setHomeTo(stall, STALL_RADIUS);
            }
            return;
        }
        personas.get(MERCHANT).ifPresent(persona -> {
            var merchant = Actor.spawn(level, persona, stall);
            merchant.serve(village.id(), village.name(), persona);
            merchant.setHomeTo(stall, STALL_RADIUS);
        });
    }

    private static BlockPos middle(Lot lot) {
        return new BlockPos(lot.origin().x() + lot.width() / 2, lot.origin().y() + 1, lot.origin().z() + lot.depth() / 2);
    }
}
