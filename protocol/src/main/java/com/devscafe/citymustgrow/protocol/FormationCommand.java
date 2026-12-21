package com.devscafe.citymustgrow.protocol;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: an order from the formations' menu (decision formacoes §4), Mount &amp; Blade's way:
 * {@code order} to the troops of {@code group} under the player's command. The server gives it where
 * the player stands and looks when it arrives, and answers with the {@link FormationState} as it now is.
 */
public record FormationCommand(Group group, Order order) implements CustomPacketPayload {

    /** Who hears the order. */
    public enum Group { ALL, INFANTRY, RANGED, CAVALRY }

    /** The pages of the menu, F1..F4. */
    public enum Category { MOVEMENT, FORMATION, FIRE, RIDING }

    /** The orders, by page; each standing order shown on the HUD is one of them. */
    public enum Order {
        FOLLOW(Category.MOVEMENT), HOLD(Category.MOVEMENT), CHARGE(Category.MOVEMENT), ADVANCE(Category.MOVEMENT),
        FALL_BACK(Category.MOVEMENT),
        LINE(Category.FORMATION), SHIELD_WALL(Category.FORMATION), LOOSE(Category.FORMATION), COLUMN(Category.FORMATION),
        WEDGE(Category.FORMATION), CIRCLE(Category.FORMATION),
        FIRE_AT_WILL(Category.FIRE), HOLD_FIRE(Category.FIRE),
        MOUNT(Category.RIDING), DISMOUNT(Category.RIDING);

        private final Category category;

        Order(Category category) {
            this.category = category;
        }

        public Category category() {
            return category;
        }

        /** The orders of page {@code category}, in the menu's order. */
        public static List<Order> of(Category category) {
            return Arrays.stream(values()).filter(order -> order.category == category).toList();
        }
    }

    public static final Type<FormationCommand> TYPE = new Type<>(ProtocolVersion.channel("formation_command"));

    public static final StreamCodec<FriendlyByteBuf, FormationCommand> CODEC = StreamCodec.of(
            (buffer, command) -> {
                buffer.writeVarInt(command.group().ordinal());
                buffer.writeVarInt(command.order().ordinal());
            },
            buffer -> new FormationCommand(PlayerSheetView.readEnum(buffer, Group.values()), PlayerSheetView.readEnum(buffer, Order.values())));

    public FormationCommand {
        Objects.requireNonNull(group, "group");
        Objects.requireNonNull(order, "order");
    }

    @Override
    public Type<FormationCommand> type() {
        return TYPE;
    }
}
