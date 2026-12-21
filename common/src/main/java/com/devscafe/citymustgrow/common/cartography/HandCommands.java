package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.cartography.Command;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.protocol.HandAct;
import java.util.Optional;
import java.util.function.BiFunction;

/**
 * What an order sent from the client asks of the core ({@link Command}); empty for a refresh or for
 * anything a client could not have meant (a kind past the last, a building id that does not parse).
 * Nothing here says whether the order stands: that is the desk's to rule.
 */
public final class HandCommands {

    private HandCommands() {
    }

    /**
     * The command {@code act} asks for in a village whose ground is at {@code y}; {@code lotAt} gives
     * the origin of the lot whose corner is a column, for orders on a building.
     */
    public static Optional<Command> of(HandAct act, int y, BiFunction<Integer, Integer, Optional<Position>> lotAt) {
        var at = new Position(act.x1(), y, act.z1());
        var to = new Position(act.x2(), y, act.z2());
        return switch (act.action()) {
            case REFRESH -> Optional.empty();
            case MARK_ZONE -> act.value() >= 0 && act.value() < ZoneKind.values().length
                    ? Optional.of(new Command.MarkZone(Zone.between(ZoneKind.values()[act.value()], act.x1(), act.z1(), act.x2(), act.z2())))
                    : Optional.empty();
            case CLEAR_ZONE -> Optional.of(new Command.ClearZone(act.x1(), act.z1()));
            case PIN -> id(act.id()).map(building -> new Command.PinBuilding(building, act.value() == 1 ? Optional.of(at) : Optional.empty()));
            case UNPIN -> Optional.of(new Command.Unpin());
            case PRIORITISE -> id(act.id()).map(need -> new Command.Prioritise(need, Integer.signum(act.value())));
            case RESET_PRIORITIES -> Optional.of(new Command.ResetPriorities());
            case DEMOLISH -> Optional.of(new Command.Demolish(lotAt.apply(act.x1(), act.z1()).orElse(at)));
            case UPGRADE -> Optional.of(new Command.Upgrade(lotAt.apply(act.x1(), act.z1()).orElse(at)));
            case DRAW_ROAD -> Optional.of(new Command.DrawRoad(at, to));
            case CANCEL_ROAD -> Optional.of(new Command.CancelRoad(act.value()));
        };
    }

    private static Optional<ResourceId> id(String raw) {
        try {
            return raw.isBlank() ? Optional.empty() : Optional.of(ResourceId.parse(raw));
        } catch (IllegalArgumentException bad) {
            return Optional.empty();
        }
    }
}
