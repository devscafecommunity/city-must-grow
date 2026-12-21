package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.protocol.FormationCommand.Group;
import com.devscafe.citymustgrow.protocol.FormationCommand.Order;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the troops under the player's command and their standing orders (decision
 * formacoes §4), for the HUD's line: one line per class that has men, sent when it changes. No lines:
 * nobody to command.
 */
public record FormationState(List<Line> lines) implements CustomPacketPayload {

    public static final FormationState NONE = new FormationState(List.of());

    /**
     * One class of troops.
     *
     * @param group    the class (never {@link Group#ALL})
     * @param count    how many men
     * @param standing the orders in force, one of each page: movement, formation, fire, riding
     */
    public record Line(Group group, int count, List<Order> standing) {

        public static final StreamCodec<FriendlyByteBuf, Line> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeVarInt(line.group().ordinal());
                    buffer.writeVarInt(line.count());
                    buffer.writeVarInt(line.standing().size());
                    line.standing().forEach(order -> buffer.writeVarInt(order.ordinal()));
                },
                buffer -> {
                    var group = PlayerSheetView.readEnum(buffer, Group.values());
                    int count = buffer.readVarInt();
                    int size = buffer.readVarInt();
                    if (size != FormationCommand.Category.values().length) {
                        throw new IllegalArgumentException("one standing order per page, got " + size);
                    }
                    var standing = new java.util.ArrayList<Order>(size);
                    for (int i = 0; i < size; i++) {
                        standing.add(PlayerSheetView.readEnum(buffer, Order.values()));
                    }
                    return new Line(group, count, standing);
                });

        public Line {
            Objects.requireNonNull(group, "group");
            standing = List.copyOf(standing);
            if (group == Group.ALL) {
                throw new IllegalArgumentException("a line is one class of troops");
            }
            if (count < 0) {
                throw new IllegalArgumentException("a negative count: " + count);
            }
            var pages = standing.stream().map(Order::category).toList();
            if (!pages.equals(List.of(FormationCommand.Category.values()))) {
                throw new IllegalArgumentException("one standing order per page, in order: " + standing);
            }
        }
    }

    public static final Type<FormationState> TYPE = new Type<>(ProtocolVersion.channel("formation_state"));

    public static final StreamCodec<FriendlyByteBuf, FormationState> CODEC = StreamCodec.of(
            (buffer, state) -> Wire.writeList(buffer, state.lines(), Line.CODEC),
            buffer -> new FormationState(Wire.readList(buffer, Line.CODEC)));

    public FormationState {
        lines = List.copyOf(lines);
    }

    /** How many men in all. */
    public int men() {
        return lines.stream().mapToInt(Line::count).sum();
    }

    @Override
    public Type<FormationState> type() {
        return TYPE;
    }
}
