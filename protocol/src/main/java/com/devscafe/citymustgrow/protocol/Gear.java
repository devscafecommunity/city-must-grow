package com.devscafe.citymustgrow.protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * What someone wears and rides, for the screens that show them whole, in 3D (decision ui-kit
 * §figuras, after Mount &amp; Blade's party screen): the item in each hand and on each part of the
 * body, the colour a dyeable helmet is dyed with (a troop's insignia), and the beast they ride.
 * When the body is loaded the client draws the entity itself; this is for those far away, whom the
 * census and the garrison still list. Ids, not stacks.
 *
 * @param worn  item ids by {@link Slot}, in its order; empty for nothing there
 * @param dye   RGB of a dyeable head item, {@link #UNDYED} for none
 * @param mount the beast they ride, {@link Mount#NONE} for none
 */
public record Gear(List<String> worn, int dye, Mount mount) {

    /** Where an item is worn or held, in the order {@link #worn} lists them. */
    public enum Slot {
        MAINHAND, OFFHAND, HEAD, CHEST, LEGS, FEET
    }

    /** No dye on the helmet. */
    public static final int UNDYED = -1;

    /** Nothing worn, nothing ridden. */
    public static final Gear NONE = new Gear(List.of(), UNDYED, Mount.NONE);

    /**
     * A beast ridden.
     *
     * @param entity its entity type id ({@code minecraft:horse}); empty for none
     * @param armor  the armor it wears ({@code minecraft:iron_horse_armor}); empty for none
     */
    public record Mount(String entity, String armor) {

        public static final Mount NONE = new Mount("", "");

        static final StreamCodec<FriendlyByteBuf, Mount> CODEC = StreamCodec.of(
                (buffer, mount) -> {
                    buffer.writeUtf(mount.entity(), Wire.MAX_STRING);
                    buffer.writeUtf(mount.armor(), Wire.MAX_STRING);
                },
                buffer -> new Mount(Wire.readString(buffer), Wire.readString(buffer)));

        public Mount {
            Objects.requireNonNull(entity, "entity");
            Objects.requireNonNull(armor, "armor");
        }

        /** Whether there is a beast. */
        public boolean shown() {
            return !entity.isEmpty();
        }
    }

    public static final StreamCodec<FriendlyByteBuf, Gear> CODEC = StreamCodec.of(
            (buffer, gear) -> {
                gear.worn().forEach(item -> buffer.writeUtf(item, Wire.MAX_STRING));
                buffer.writeInt(gear.dye());
                Mount.CODEC.encode(buffer, gear.mount());
            },
            buffer -> {
                var worn = new ArrayList<String>();
                for (int i = 0; i < Slot.values().length; i++) {
                    worn.add(Wire.readString(buffer));
                }
                return new Gear(worn, buffer.readInt(), Mount.CODEC.decode(buffer));
            });

    /** {@code worn} is padded with nothing to one entry per {@link Slot}; a longer list is refused. */
    public Gear {
        Objects.requireNonNull(mount, "mount");
        if (worn.size() > Slot.values().length) {
            throw new IllegalArgumentException("more items than slots: " + worn);
        }
        var padded = new ArrayList<String>(worn);
        while (padded.size() < Slot.values().length) {
            padded.add("");
        }
        worn = List.copyOf(padded);
    }

    /** The item id in {@code slot}, empty for none. */
    public String worn(Slot slot) {
        return worn.get(slot.ordinal());
    }

    /** Whether they ride a beast. */
    public boolean mounted() {
        return mount.shown();
    }

    /** Whether a dyeable helmet is dyed. */
    public boolean dyed() {
        return dye != UNDYED;
    }
}
