package com.devscafe.citymustgrow.protocol;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Small encoding helpers shared by the payloads. */
final class Wire {

    /** Strings on the wire are capped: names, ids and translation keys, never prose. */
    static final int MAX_STRING = 256;
    /** Lists on the wire are capped so a bad packet cannot ask for a huge allocation. */
    static final int MAX_LIST = 256;

    /** A capped string, as an element of a list. */
    static final StreamCodec<FriendlyByteBuf, String> STRING = StreamCodec.of(
            (buffer, text) -> buffer.writeUtf(text, MAX_STRING), Wire::readString);

    private Wire() {
    }

    static String readString(FriendlyByteBuf buffer) {
        return buffer.readUtf(MAX_STRING);
    }

    static <T> void writeList(FriendlyByteBuf buffer, List<T> list, StreamCodec<FriendlyByteBuf, T> codec) {
        buffer.writeVarInt(Math.min(list.size(), MAX_LIST));
        list.stream().limit(MAX_LIST).forEach(element -> codec.encode(buffer, element));
    }

    static <T> List<T> readList(FriendlyByteBuf buffer, StreamCodec<FriendlyByteBuf, T> codec) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MAX_LIST) {
            throw new IllegalArgumentException("list too long on the wire: " + size);
        }
        var list = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) {
            list.add(codec.decode(buffer));
        }
        return List.copyOf(list);
    }
}
