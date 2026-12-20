package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.core.reading.Bookmark;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * What a skill book carries (decision livros §4): which book it is ({@code citymustgrow:book}, the
 * id of a data pack's book, so a data pack adds books without code) and, while someone reads it, the
 * bookmark ({@code citymustgrow:bookmark}). Both are saved with the stack and sent to the client
 * (the bookmark draws the reading bar on the item).
 */
public final class BookComponents {

    public static final Identifier BOOK_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "book");
    public static final Identifier BOOKMARK_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "bookmark");
    public static final ResourceKey<DataComponentType<?>> BOOK_KEY = ResourceKey.create(Registries.DATA_COMPONENT_TYPE, BOOK_ID);
    public static final ResourceKey<DataComponentType<?>> BOOKMARK_KEY = ResourceKey.create(Registries.DATA_COMPONENT_TYPE, BOOKMARK_ID);

    static final Codec<Bookmark> BOOKMARK_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("reader").forGetter(Bookmark::reader),
            Codec.LONG.fieldOf("copy").forGetter(Bookmark::copy),
            Codec.INT.fieldOf("read").forGetter(Bookmark::read),
            Codec.INT.fieldOf("total").forGetter(Bookmark::total)
    ).apply(instance, Bookmark::new));

    static final StreamCodec<ByteBuf, Bookmark> BOOKMARK_STREAM = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Bookmark::reader,
            ByteBufCodecs.VAR_LONG, Bookmark::copy,
            ByteBufCodecs.VAR_INT, Bookmark::read,
            ByteBufCodecs.VAR_INT, Bookmark::total,
            Bookmark::new);

    private static DataComponentType<String> book;
    private static DataComponentType<Bookmark> bookmark;

    private BookComponents() {
    }

    /** A new book component type, for the loader to register under {@link #BOOK_KEY}. */
    public static DataComponentType<String> createBook() {
        return DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();
    }

    /** A new bookmark component type, for the loader to register under {@link #BOOKMARK_KEY}. */
    public static DataComponentType<Bookmark> createBookmark() {
        return DataComponentType.<Bookmark>builder().persistent(BOOKMARK_CODEC).networkSynchronized(BOOKMARK_STREAM).build();
    }

    /** The registered types; loaders bind them once registered. */
    public static void bind(DataComponentType<String> registeredBook, DataComponentType<Bookmark> registeredBookmark) {
        book = registeredBook;
        bookmark = registeredBookmark;
    }

    public static DataComponentType<String> book() {
        if (book == null) {
            throw new IllegalStateException("the book component is not registered yet");
        }
        return book;
    }

    public static DataComponentType<Bookmark> bookmark() {
        if (bookmark == null) {
            throw new IllegalStateException("the bookmark component is not registered yet");
        }
        return bookmark;
    }
}
